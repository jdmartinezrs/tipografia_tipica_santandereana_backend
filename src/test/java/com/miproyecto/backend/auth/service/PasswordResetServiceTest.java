package com.miproyecto.backend.auth.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.auth.model.PasswordResetToken;
import com.miproyecto.backend.auth.repository.PasswordResetTokenRepository;
import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import com.miproyecto.backend.notificacion.EmailService;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** Pruebas de RF-03 (docs/specs/RF-03-recuperacion-password.md), una por criterio de aceptación. */
@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {
    @Mock UsuarioRepository usuarioRepository;
    @Mock PasswordResetTokenRepository tokenRepository;
    @Mock RefreshTokenRepository refreshRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock EmailService emailService;
    PasswordResetService service;
    Usuario usuario;

    @BeforeEach void setup() {
        service = new PasswordResetService(usuarioRepository, tokenRepository, refreshRepository, passwordEncoder, emailService);
        ReflectionTestUtils.setField(service, "tokenMinutes", 10L);
        ReflectionTestUtils.setField(service, "maxRequests", 3);
        ReflectionTestUtils.setField(service, "windowMinutes", 15L);
        ReflectionTestUtils.setField(service, "frontendUrl", "http://localhost:4200");
        usuario = new Usuario();
        usuario.setUsuarioId(1L); usuario.setNombre("Ana"); usuario.setUsername("ana");
        usuario.setEmail("ana@correo.com"); usuario.setPasswordHash("hash-viejo");
        usuario.setEstado(Usuario.Estado.ACTIVO);
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private PasswordResetToken token(OffsetDateTime expiracion) {
        PasswordResetToken t = new PasswordResetToken();
        t.setUsuario(usuario); t.setTokenHash("x"); t.setFechaCreacion(OffsetDateTime.now().minusMinutes(1));
        t.setFechaExpiracion(expiracion); t.setInvalidado(false);
        return t;
    }

    private String solicitarYCapturarToken() {
        when(usuarioRepository.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));
        service.solicitar("  Ana@Correo.com ");
        ArgumentCaptor<String> enlace = ArgumentCaptor.forClass(String.class);
        verify(emailService).enviarEnlaceRecuperacion(eq("ana@correo.com"), eq("Ana"), enlace.capture());
        return enlace.getValue().substring(enlace.getValue().indexOf("token=") + "token=".length());
    }

    // CA-1
    @Test void solicitudConCorreoRegistradoEnviaEnlace() {
        when(usuarioRepository.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));
        service.solicitar("  Ana@Correo.com ");

        ArgumentCaptor<PasswordResetToken> guardado = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).save(guardado.capture());
        PasswordResetToken t = guardado.getValue();
        assertSame(usuario, t.getUsuario());
        assertFalse(t.isInvalidado());
        assertNull(t.getFechaUso());
        long minutos = java.time.Duration.between(t.getFechaCreacion(), t.getFechaExpiracion()).toMinutes();
        assertEquals(10, minutos);

        ArgumentCaptor<String> enlace = ArgumentCaptor.forClass(String.class);
        verify(emailService).enviarEnlaceRecuperacion(eq("ana@correo.com"), eq("Ana"), enlace.capture());
        assertTrue(enlace.getValue().startsWith("http://localhost:4200/auth/restablecer-password?token="));
    }

    // CA-2
    @Test void solicitudConCorreoInexistenteRespondeIgualSinEnviar() {
        when(usuarioRepository.findByEmailIgnoreCase("nadie@correo.com")).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> service.solicitar("nadie@correo.com"));
        verify(tokenRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    // CA-3
    @Test void usuarioInactivoNoRecibeCorreo() {
        usuario.setEstado(Usuario.Estado.INACTIVO);
        when(usuarioRepository.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));
        assertDoesNotThrow(() -> service.solicitar("ana@correo.com"));
        verify(tokenRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    // CA-4
    @Test void superarLimiteNoEnviaCorreo() {
        when(usuarioRepository.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));
        when(tokenRepository.countByUsuarioUsuarioIdAndFechaCreacionAfter(eq(1L), any())).thenReturn(3L);
        assertDoesNotThrow(() -> service.solicitar("ana@correo.com"));
        verify(tokenRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    // CA-5
    @Test void tokenExpiradoEsRechazado() {
        when(tokenRepository.findLockedByTokenHash(anyString()))
                .thenReturn(Optional.of(token(OffsetDateTime.now().minusSeconds(1))));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.restablecer("token", "NuevaClave123"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("hash-viejo", usuario.getPasswordHash());
        verify(passwordEncoder, never()).encode(any());
    }

    // CA-6
    @Test void tokenUsadoEsRechazado() {
        PasswordResetToken usado = token(OffsetDateTime.now().plusMinutes(5));
        usado.setFechaUso(OffsetDateTime.now().minusMinutes(1));
        when(tokenRepository.findLockedByTokenHash(anyString())).thenReturn(Optional.of(usado));
        assertThrows(ResponseStatusException.class, () -> service.restablecer("token", "NuevaClave123"));
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(usado));
        assertThrows(ResponseStatusException.class, () -> service.validar("token"));
        assertEquals("hash-viejo", usuario.getPasswordHash());
    }

    // CA-7
    @Test void nuevaSolicitudInvalidaTokensAnteriores() {
        when(usuarioRepository.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));
        service.solicitar("ana@correo.com");
        verify(tokenRepository).invalidarActivosDeUsuario(1L);

        PasswordResetToken invalidado = token(OffsetDateTime.now().plusMinutes(5));
        invalidado.setInvalidado(true);
        when(tokenRepository.findLockedByTokenHash(anyString())).thenReturn(Optional.of(invalidado));
        assertThrows(ResponseStatusException.class, () -> service.restablecer("token", "NuevaClave123"));
    }

    // CA-8
    @Test void restablecerConTokenValidoActualizaPassword() throws Exception {
        usuario.setIntentosFallidos((short) 4); usuario.setBloqueadoHasta(OffsetDateTime.now().plusMinutes(1));
        PasswordResetToken vigente = token(OffsetDateTime.now().plusMinutes(5));
        when(tokenRepository.findLockedByTokenHash(sha256("token-valido"))).thenReturn(Optional.of(vigente));
        when(passwordEncoder.encode("NuevaClave123")).thenReturn("hash-nuevo");

        service.restablecer("token-valido", "NuevaClave123");

        assertEquals("hash-nuevo", usuario.getPasswordHash());
        assertEquals((short) 0, usuario.getIntentosFallidos());
        assertNull(usuario.getBloqueadoHasta());
        assertNotNull(vigente.getFechaUso());
        verify(usuarioRepository).save(usuario);
        verify(tokenRepository).invalidarActivosDeUsuario(1L);
        verify(refreshRepository).revokeAllByUsuarioId(1L);
        verify(emailService).enviarAvisoCambioPassword("ana@correo.com", "Ana");
    }

    @Test void validarTokenVigenteNoLanza() throws Exception {
        when(tokenRepository.findByTokenHash(sha256("token-valido")))
                .thenReturn(Optional.of(token(OffsetDateTime.now().plusMinutes(5))));
        assertDoesNotThrow(() -> service.validar("token-valido"));
    }

    @Test void tokenInexistenteEsRechazado() {
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.validar("nada"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals(PasswordResetService.MENSAJE_ENLACE_INVALIDO, ex.getReason());
    }

    // CA-10
    @Test void seGuardaSoloElHashDelToken() throws Exception {
        String tokenEnClaro = solicitarYCapturarToken();
        ArgumentCaptor<PasswordResetToken> guardado = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).save(guardado.capture());
        assertNotEquals(tokenEnClaro, guardado.getValue().getTokenHash());
        assertEquals(sha256(tokenEnClaro), guardado.getValue().getTokenHash());
        assertTrue(tokenEnClaro.length() >= 43, "32 bytes en Base64 URL-safe");
    }

    @Test void tokensGeneradosSonUnicos() {
        when(usuarioRepository.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));
        service.solicitar("ana@correo.com");
        service.solicitar("ana@correo.com");
        ArgumentCaptor<PasswordResetToken> guardados = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository, times(2)).save(guardados.capture());
        assertNotEquals(guardados.getAllValues().get(0).getTokenHash(), guardados.getAllValues().get(1).getTokenHash());
    }

    // RN-1
    @Test void expiracionMayorA10MinutosNoSePermite() {
        ReflectionTestUtils.setField(service, "tokenMinutes", 11L);
        assertThrows(IllegalStateException.class, () -> service.validarConfiguracion());
        ReflectionTestUtils.setField(service, "tokenMinutes", 0L);
        assertThrows(IllegalStateException.class, () -> service.validarConfiguracion());
        ReflectionTestUtils.setField(service, "tokenMinutes", 10L);
        assertDoesNotThrow(() -> service.validarConfiguracion());
    }
}
