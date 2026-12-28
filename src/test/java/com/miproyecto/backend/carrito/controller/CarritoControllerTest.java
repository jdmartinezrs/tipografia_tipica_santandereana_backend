package com.miproyecto.backend.carrito.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miproyecto.backend.carrito.dto.CarritoItemRequest;
import com.miproyecto.backend.carrito.service.CarritoService;
import com.miproyecto.backend.config.GlobalExceptionHandler;
import com.miproyecto.backend.config.PasswordConfig;
import com.miproyecto.backend.config.SecurityConfig;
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

/** RF-12 a RF-15 · Permisos y datos que acepta la API. */
@WebMvcTest(controllers = CarritoController.class)
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class CarritoControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;
    @MockitoBean CarritoService service;

    private static RequestPostProcessor rol(String rol) {
        return jwt().jwt(j -> j.subject("ana")).authorities(List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    private static List<Supplier<MockHttpServletRequestBuilder>> rutas() {
        return List.of(() -> get("/api/carrito"),
                () -> post("/api/carrito/items").contentType("application/json").content("{\"tipografiaId\":1,\"licenciaId\":2,\"familia\":true}"),
                () -> patch("/api/carrito/items/9").contentType("application/json").content("{\"licenciaId\":2}"),
                () -> post("/api/carrito/cupon").contentType("application/json").content("{\"codigo\":\"PROMO\",\"descuento\":999}"),
                () -> delete("/api/carrito/cupon"),
                () -> delete("/api/carrito/items/9"));
    }

    // RN-1
    @Test void soloElClienteUsaElCarrito() throws Exception {
        for (var ruta : rutas()) {
            mvc.perform(ruta.get()).andExpect(status().isUnauthorized());
            mvc.perform(ruta.get().with(rol("ADMIN"))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
        for (var ruta : rutas()) mvc.perform(ruta.get().with(rol("CLIENTE"))).andExpect(status().isOk());
        verify(service).quitar("ana", 9L);
        verify(service).aplicarCupon("ana", "PROMO");                                      // RF-19 RN-8
    }

    // RF-15 · RN-8
    @Test void ignoraLosPreciosEnviadosPorElCliente() throws Exception {
        mvc.perform(post("/api/carrito/items").with(rol("CLIENTE")).contentType("application/json")
                .content("{\"tipografiaId\":1,\"licenciaId\":2,\"varianteIds\":[10],\"precio\":1,\"subtotal\":1,\"total\":1}")).andExpect(status().isOk());
        verify(service).agregar("ana", new CarritoItemRequest(1L, 2L, List.of(10L), false));
    }

    @Test void exigeFuenteYLicencia() throws Exception {
        mvc.perform(post("/api/carrito/items").with(rol("CLIENTE")).contentType("application/json").content("{\"tipografiaId\":1}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("Elige una licencia"));
        verifyNoInteractions(service);
    }
}
