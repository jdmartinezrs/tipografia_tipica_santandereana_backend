package com.miproyecto.backend.auth.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.miproyecto.backend.auth.service.PasswordResetService;
import com.miproyecto.backend.config.GlobalExceptionHandler;
import com.miproyecto.backend.config.PasswordConfig;
import com.miproyecto.backend.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** RF-03: contrato HTTP y acceso público (CA-2, CA-9, CA-11). */
@WebMvcTest(PasswordResetController.class)
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class PasswordResetControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean PasswordResetService service;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;

    private static final String BASE = "/api/auth/password";

    // CA-11 + CA-2: público y siempre la misma respuesta
    @Test void olvidoEsPublicoYRespondeAceptadoConMensajeGenerico() throws Exception {
        mvc.perform(post(BASE + "/olvido").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"ana@correo.com\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.mensaje").value(PasswordResetService.MENSAJE_SOLICITUD));
        verify(service).solicitar("ana@correo.com");
    }

    @Test void olvidoConCorreoInvalidoResponde400() throws Exception {
        mvc.perform(post(BASE + "/olvido").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"no-es-correo\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // CA-11
    @Test void validarEsPublicoYResponde204() throws Exception {
        mvc.perform(post(BASE + "/validar").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"abc\"}"))
                .andExpect(status().isNoContent());
        verify(service).validar("abc");
    }

    @Test void validarTokenInvalidoResponde400ConMensajeGenerico() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, PasswordResetService.MENSAJE_ENLACE_INVALIDO))
                .when(service).validar("malo");
        mvc.perform(post(BASE + "/validar").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"malo\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(PasswordResetService.MENSAJE_ENLACE_INVALIDO));
    }

    // CA-11
    @Test void restablecerEsPublicoYResponde204() throws Exception {
        mvc.perform(post(BASE + "/restablecer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"abc\",\"passwordNueva\":\"NuevaClave123\"}"))
                .andExpect(status().isNoContent());
        verify(service).restablecer("abc", "NuevaClave123");
    }

    // CA-9: contraseña débil no llega al servicio, así que el token no se consume
    @Test void passwordDebilEsRechazadaSinConsumirToken() throws Exception {
        mvc.perform(post(BASE + "/restablecer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"abc\",\"passwordNueva\":\"solotexto\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/restablecer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"abc\",\"passwordNueva\":\"Ab1\"}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).restablecer(anyString(), anyString());
    }
}
