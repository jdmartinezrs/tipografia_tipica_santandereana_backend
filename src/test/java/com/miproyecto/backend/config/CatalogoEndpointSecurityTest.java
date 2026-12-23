package com.miproyecto.backend.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import com.miproyecto.backend.tipografia.controller.CatalogoController;
import com.miproyecto.backend.tipografia.dto.CatalogoDetalleResponse;
import com.miproyecto.backend.tipografia.dto.CatalogoListadoResponse;
import com.miproyecto.backend.tipografia.service.CatalogoService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CatalogoController.class)
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class CatalogoEndpointSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;
    @MockitoBean CatalogoService catalogoService;

    @Test void sinTokenEs401YRolesClienteYAdminPuedenLeerAmbasRutas() throws Exception {
        mvc.perform(get("/api/catalogo/tipografias")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/catalogo/tipografias/slug")).andExpect(status().isUnauthorized());
        whenList();
        whenDetail();
        for (String role : List.of("ROLE_CLIENTE", "ROLE_ADMIN")) {
            var user = jwt().authorities(List.of(new SimpleGrantedAuthority(role)));
            mvc.perform(get("/api/catalogo/tipografias").with(user)).andExpect(status().isOk());
            mvc.perform(get("/api/catalogo/tipografias/slug").with(user)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/catalogo/tipografias").header("Origin", "http://localhost:4200")
                        .with(jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }

    private void whenList() {
        org.mockito.Mockito.when(catalogoService.listar(org.mockito.ArgumentMatchers.any(CatalogoService.Filtros.class),
                org.mockito.ArgumentMatchers.eq(0), org.mockito.ArgumentMatchers.eq(12)))
                .thenReturn(new CatalogoListadoResponse(List.of(), 0, 12, 0, 0));
    }

    private void whenDetail() {
        org.mockito.Mockito.when(catalogoService.detalle("slug"))
                .thenReturn(new CatalogoDetalleResponse(1L, "Fuente", "slug", null, "Artista", null, "Sans", null, List.of(), null, List.of()));
    }
}
