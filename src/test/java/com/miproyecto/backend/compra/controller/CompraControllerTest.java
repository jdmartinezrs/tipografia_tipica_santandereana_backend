package com.miproyecto.backend.compra.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miproyecto.backend.compra.service.CompraService;
import com.miproyecto.backend.compra.service.PagoService;
import com.miproyecto.backend.config.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** RF-16 · Permisos y datos que acepta la API. */
@WebMvcTest(controllers = CompraController.class)
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {"app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", "app.frontend.url=http://localhost:4200"})
class CompraControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;
    @MockitoBean PagoService pagos;
    @MockitoBean CompraService compras;

    private static RequestPostProcessor rol(String rol) {
        return jwt().jwt(j -> j.subject("ana")).authorities(List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    private static MockHttpServletRequestBuilder json(String ruta, String cuerpo) { return post(ruta).contentType("application/json").content(cuerpo); }

    @Test void soloElClientePaga() throws Exception {
        List<Supplier<MockHttpServletRequestBuilder>> rutas = List.of(() -> json("/api/compras", "{\"total\":65}"),
                () -> json("/api/compras/confirmar", "{\"transaccionId\":\"1-2\"}"), () -> get("/api/compras/5"));
        for (var ruta : rutas) {
            mvc.perform(ruta.get()).andExpect(status().isUnauthorized());
            mvc.perform(ruta.get().with(rol("ADMIN"))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(pagos, compras);
        for (var ruta : rutas) mvc.perform(ruta.get().with(rol("CLIENTE"))).andExpect(status().is2xxSuccessful());
        verify(compras).ver("ana", 5L);
    }

    // CA-2: aunque alguien envíe datos de tarjeta, no pasan del controlador
    @Test void ignoraLosDatosDeTarjeta() throws Exception {
        mvc.perform(json("/api/compras", "{\"total\":65,\"numeroTarjeta\":\"4242424242424242\",\"cvc\":\"123\"}").with(rol("CLIENTE"))).andExpect(status().isCreated());
        verify(pagos).iniciar("ana", new BigDecimal("65"));
        verifyNoMoreInteractions(pagos);
    }

    @Test void validaLosDatos() throws Exception {
        for (String cuerpo : List.of("{}", "{\"transaccionId\":\"../merchants\"}", "{\"transaccionId\":\"\"}"))
            mvc.perform(json("/api/compras/confirmar", cuerpo).with(rol("CLIENTE"))).andExpect(status().isBadRequest());
        mvc.perform(json("/api/compras", "{}").with(rol("CLIENTE"))).andExpect(status().isBadRequest());
        verifyNoInteractions(pagos);
    }

    @Test void elRegresoSoloLlevaALaTienda() throws Exception {
        String tienda = "http://localhost:4200/carrito/resultado";
        mvc.perform(get("/api/pagos/wompi/regreso").param("id", "1-2")).andExpect(status().isFound()).andExpect(redirectedUrl(tienda + "?id=1-2"));
        for (String id : List.of("", "//otro.example", "1&x=2"))
            mvc.perform(get("/api/pagos/wompi/regreso").param("id", id)).andExpect(status().isFound()).andExpect(redirectedUrl(tienda));
        verifyNoInteractions(pagos);
    }

    // RN-6
    @Test void elWebhookNoPideSesionPeroSiFirma() throws Exception {
        mvc.perform(json("/api/pagos/wompi/eventos", "{\"event\":\"transaction.updated\"}")).andExpect(status().isOk());
        doThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Firma inválida")).when(pagos).recibirEvento(any());
        mvc.perform(json("/api/pagos/wompi/eventos", "{}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/pagos/wompi/eventos")).andExpect(status().isUnauthorized());
    }
}
