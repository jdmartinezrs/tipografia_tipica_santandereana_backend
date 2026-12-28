package com.miproyecto.backend.cupon.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.miproyecto.backend.config.*;
import com.miproyecto.backend.cupon.dto.CuponDtos.Guardar;
import com.miproyecto.backend.cupon.model.Cupon;
import com.miproyecto.backend.cupon.service.CuponAdminService;
import java.math.BigDecimal;
import java.time.LocalDate;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** RF-19 · Solo el administrador gestiona cupones. */
@WebMvcTest(controllers = AdminCuponController.class)
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class AdminCuponControllerTest {
    private static final String VALIDO = "{\"codigo\":\"PROMO\",\"tipo\":\"FIJO\",\"valor\":3000,\"inicio\":\"2027-01-01\"}";
    @Autowired MockMvc mvc;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;
    @MockitoBean CuponAdminService service;

    private static RequestPostProcessor rol(String rol) { return jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_" + rol))); }

    @Test void soloElAdministradorTieneAcceso() throws Exception {
        List<Supplier<MockHttpServletRequestBuilder>> rutas = List.of(() -> get("/api/admin/cupones"),
                () -> post("/api/admin/cupones").contentType("application/json").content(VALIDO),
                () -> put("/api/admin/cupones/7").contentType("application/json").content(VALIDO),
                () -> patch("/api/admin/cupones/7/estado").contentType("application/json").content("{\"activo\":false}"));
        for (var ruta : rutas) {
            mvc.perform(ruta.get()).andExpect(status().isUnauthorized());
            mvc.perform(ruta.get().with(rol("CLIENTE"))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
        for (var ruta : rutas) mvc.perform(ruta.get().with(rol("ADMIN"))).andExpect(status().is2xxSuccessful());
        verify(service).crear(new Guardar("PROMO", Cupon.Tipo.FIJO, new BigDecimal("3000"), LocalDate.of(2027, 1, 1), null, null, null, null));
        verify(service).cambiarEstado(7L, false);
    }

    @Test void validaLosDatos() throws Exception {
        for (String malo : List.of(VALIDO.replace("PROMO", "A B"), VALIDO.replace("3000", "0"), VALIDO.replace("3000", "-5"),
                VALIDO.replace("FIJO", "OTRO"), VALIDO.replace("}", ",\"limiteTotal\":0}"), "{}"))
            mvc.perform(post("/api/admin/cupones").with(rol("ADMIN")).contentType("application/json").content(malo)).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
