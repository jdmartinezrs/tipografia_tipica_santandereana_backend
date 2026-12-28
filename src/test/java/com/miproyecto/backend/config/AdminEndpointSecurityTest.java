package com.miproyecto.backend.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miproyecto.backend.tipografia.controller.AdminCatalogController;
import com.miproyecto.backend.tipografia.controller.AdminTipografiaController;
import com.miproyecto.backend.tipografia.service.FontUploadService;
import com.miproyecto.backend.tipografia.service.TipografiaAdminService;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(controllers = {AdminCatalogController.class, AdminTipografiaController.class})
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class AdminEndpointSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;
    @MockitoBean FontUploadService fontUploadService;
    @MockitoBean TipografiaAdminService tipografiaAdminService;

    private List<Supplier<MockHttpServletRequestBuilder>> adminRequests() {
        return List.of(
                () -> get("/api/admin/artistas"),
                () -> get("/api/admin/categorias"),
                () -> get("/api/admin/tipografias"),
                () -> get("/api/admin/tipografias/1"),
                () -> post("/api/admin/tipografias").contentType("application/json")
                        .content("{\"nombre\":\"Roboto\",\"artistaId\":1,\"categoriaId\":2}"),
                () -> patch("/api/admin/tipografias/1/estado").contentType("application/json")
                        .content("{\"estado\":\"OCULTA\"}"),
                () -> put("/api/admin/tipografias/1/precios").contentType("application/json")
                        .content("{\"pesos\":[{\"id\":3,\"precio\":60}],\"precioFamilia\":null}"));
    }

    // Precios de una fuente · RN-3 y RN-4
    @Test void rejectsInvalidPrices() throws Exception {
        for (String pesos : List.of("null", "[null]", "[{\"id\":3}]", "[{\"precio\":5}]", "[{\"id\":3,\"precio\":0}]", "[{\"id\":3,\"precio\":1.999}]"))
            mvc.perform(put("/api/admin/tipografias/1/precios").contentType("application/json").content("{\"pesos\":" + pesos + "}")
                    .with(jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))))).andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(tipografiaAdminService);
    }

    @Test void allAdminEndpointsRejectMissingTokenAndClientRole() throws Exception {
        for (Supplier<MockHttpServletRequestBuilder> request : adminRequests()) {
            mvc.perform(request.get()).andExpect(status().isUnauthorized());
            mvc.perform(request.get().with(jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/admin/tipografias/1/variantes")
                        .file(new org.springframework.mock.web.MockMultipartFile("files", "a.woff2", "font/woff2", new byte[] {'w','O','F','2'}))
                        .param("precio", "10"))
                .andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/admin/tipografias/1/variantes")
                        .file(new org.springframework.mock.web.MockMultipartFile("files", "a.woff2", "font/woff2", new byte[] {'w','O','F','2'}))
                        .param("precio", "10")
                        .with(jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))))
                .andExpect(status().isForbidden());
    }

    @Test void adminCanReachEveryAdminEndpoint() throws Exception {
        int index = 0;
        for (Supplier<MockHttpServletRequestBuilder> request : adminRequests()) {
            int expected = index++ == 4 ? 201 : 200;
            mvc.perform(request.get().with(jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))))
                    .andExpect(status().is(expected));
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/admin/tipografias/1/variantes")
                        .file(new org.springframework.mock.web.MockMultipartFile("files", "a.woff2", "font/woff2", new byte[] {'w','O','F','2'}))
                        .param("precio", "10")
                        .with(jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))))
                .andExpect(status().isOk());
    }
}
