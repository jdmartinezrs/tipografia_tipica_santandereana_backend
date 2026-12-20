package com.miproyecto.backend.ubicacion;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.miproyecto.backend.config.GlobalExceptionHandler;
import com.miproyecto.backend.config.PasswordConfig;
import com.miproyecto.backend.config.SecurityConfig;
import com.miproyecto.backend.ubicacion.controller.UbicacionController;
import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.*;
import com.miproyecto.backend.ubicacion.provider.UbicacionNoDisponibleException;
import com.miproyecto.backend.ubicacion.service.UbicacionService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** RF-04 · Endpoints públicos de ubicación. */
@WebMvcTest(UbicacionController.class)
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class UbicacionControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean UbicacionService service;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;

    @Test void paisesSonPublicosYCacheables() throws Exception {
        when(service.paises()).thenReturn(List.of(new PaisResponse("CO", "Colombia", "+57")));
        mvc.perform(get("/api/ubicaciones/paises"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=86400")))
                .andExpect(jsonPath("$[0].iso2").value("CO"))
                .andExpect(jsonPath("$[0].indicativo").value("+57"));
    }

    @Test void departamentosYCiudadesSonPublicos() throws Exception {
        when(service.departamentos("CO")).thenReturn(List.of(new DepartamentoResponse("SAN", "Santander")));
        when(service.ciudades("CO", "SAN")).thenReturn(List.of(new CiudadResponse(20768, "Bucaramanga")));
        mvc.perform(get("/api/ubicaciones/paises/CO/departamentos")).andExpect(status().isOk()).andExpect(jsonPath("$[0].iso").value("SAN"));
        mvc.perform(get("/api/ubicaciones/paises/CO/departamentos/SAN/ciudades")).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(20768));
    }

    @Test void apiCaidaResponde503ConMensaje() throws Exception {
        when(service.paises()).thenThrow(new UbicacionNoDisponibleException(null));
        mvc.perform(get("/api/ubicaciones/paises"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.mensaje").value(UbicacionNoDisponibleException.MENSAJE));
    }
}
