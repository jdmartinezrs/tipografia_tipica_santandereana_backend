package com.miproyecto.backend.artista.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miproyecto.backend.artista.dto.ArtistaAdminRequest;
import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.artista.service.ArtistaAdminService;
import com.miproyecto.backend.artista.service.ArtistaService;
import com.miproyecto.backend.config.GlobalExceptionHandler;
import com.miproyecto.backend.config.PasswordConfig;
import com.miproyecto.backend.config.SecurityConfig;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** RF-10 · Permisos y formulario multipart (docs/specs/RF-10-perfil-artista.md). */
@WebMvcTest(controllers = {AdminArtistaController.class, PerfilArtistaController.class})
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class AdminArtistaControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;
    @MockitoBean ArtistaAdminService service;
    @MockitoBean ArtistaService artistaService;

    private static RequestPostProcessor rol(String rol) { return jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_" + rol))); }

    private static List<Supplier<AbstractMockHttpServletRequestBuilder<?>>> rutasAdmin() {
        return List.of(
                () -> get("/api/admin/artistas/listado"),
                () -> get("/api/admin/artistas/7"),
                () -> multipart("/api/admin/artistas").param("nombre", "Roda").param("pais", "Colombia"),
                () -> multipart(HttpMethod.PUT, "/api/admin/artistas/7").param("nombre", "Roda").param("pais", "Colombia"),
                () -> patch("/api/admin/artistas/7/estado").contentType("application/json").content("{\"estado\":\"INACTIVO\"}"));
    }

    // RN-11
    @Test void soloElAdministradorUsaLasRutasDeGestion() throws Exception {
        for (var ruta : rutasAdmin()) {
            mvc.perform(ruta.get()).andExpect(status().isUnauthorized());
            mvc.perform(ruta.get().with(rol("CLIENTE"))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
        for (var ruta : rutasAdmin()) mvc.perform(ruta.get().with(rol("ADMIN"))).andExpect(status().is2xxSuccessful());
        verify(service).cambiarEstado(7L, Artista.Estado.INACTIVO);
    }

    @Test void elPerfilExigeSesion() throws Exception {
        mvc.perform(get("/api/catalogo/artistas/7")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/catalogo/artistas/7").with(rol("CLIENTE"))).andExpect(status().isOk());
        verify(artistaService).perfil(7L);
    }

    @Test void recibeLosCamposYLaFotoEnUnaSolaPeticion() throws Exception {
        byte[] bytes = {1, 2, 3};
        mvc.perform(multipart(HttpMethod.PUT, "/api/admin/artistas/7").file(new MockMultipartFile("foto", "a.jpg", "image/jpeg", bytes))
                .param("nombre", "Roda").param("pais", "Colombia").param("biografia", "Bio").with(rol("ADMIN"))).andExpect(status().isOk());
        verify(service).actualizar(eq(7L), eq(new ArtistaAdminRequest("Roda", "Colombia", "Bio", null)), eq(bytes));
    }

    // RN-6
    @Test void nombreYPaisSonObligatorios() throws Exception {
        mvc.perform(multipart("/api/admin/artistas").param("nombre", " ").param("pais", "Colombia").with(rol("ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("El nombre es obligatorio"));
        mvc.perform(multipart("/api/admin/artistas").param("nombre", "Roda").param("pais", "Colombia").param("biografia", "x".repeat(2001)).with(rol("ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("La biografía no puede superar 2000 caracteres"));
        verifyNoInteractions(service);
    }
}
