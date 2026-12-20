package com.miproyecto.backend.auth.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.auth.model.RefreshToken;
import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import com.miproyecto.backend.auth.security.LoginRateLimiter;
import com.miproyecto.backend.auth.security.SesionActivaValidator;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** RF-02 · Autenticación y bloqueo (docs/specs/RF-02-autenticacion-bloqueo.md). */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    static final PasswordEncoder ENCODER = new BCryptPasswordEncoder(4);
    static final String IP = "10.0.0.1";
    @Mock UsuarioRepository usuarioRepository;
    @Mock RefreshTokenRepository refreshRepository;
    @Mock JwtEncoder jwtEncoder;
    LoginRateLimiter limiter;
    AuthService service;
    Usuario usuario;

    @BeforeEach void setup() {
        limiter = new LoginRateLimiter(20, Duration.ofMinutes(15), 5, Duration.ofMinutes(1), Clock.systemUTC());
        service = new AuthService(usuarioRepository, refreshRepository, jwtEncoder, ENCODER, limiter);
        ReflectionTestUtils.setField(service, "accessMinutes", 15L);
        ReflectionTestUtils.setField(service, "refreshHours", 12L);
        ReflectionTestUtils.setField(service, "idleMinutes", 15L);
        ReflectionTestUtils.setField(service, "maxAttempts", 5);
        ReflectionTestUtils.setField(service, "lockMinutes", 1L);
        usuario = new Usuario(); usuario.setUsuarioId(1L); usuario.setUsername("ana"); usuario.setRol(Usuario.Rol.CLIENTE);
        usuario.setPasswordHash(ENCODER.encode("clave1234"));
        lenient().when(usuarioRepository.findForUpdateByUsername("ana")).thenReturn(Optional.of(usuario));
        lenient().when(jwtEncoder.encode(any())).thenReturn(Jwt.withTokenValue("access-token").header("alg", "HS256").claim("sub", "ana").build());
    }

    ResponseStatusException falla(String user, String clave) {
        return assertThrows(ResponseStatusException.class, () -> service.login(user, clave, IP));
    }

    // CA-1
    @Test void loginCorrectoEmiteTokensConSesion() {
        var result = service.login("ana", "clave1234", IP);
        assertEquals("Bearer", result.tokenType()); assertEquals(900, result.expiresIn());
        ArgumentCaptor<JwtEncoderParameters> params = ArgumentCaptor.forClass(JwtEncoderParameters.class);
        verify(jwtEncoder).encode(params.capture());
        String sid = params.getValue().getClaims().getClaim(SesionActivaValidator.CLAIM);
        ArgumentCaptor<RefreshToken> refresh = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshRepository).save(refresh.capture());
        assertEquals(UUID.fromString(sid), refresh.getValue().getSesionId());
        assertEquals("tipografia-api", params.getValue().getClaims().getClaimAsString("iss"));
        // RF-06: el frontend recibe el mismo tiempo de inactividad que aplica el backend
        assertEquals(15, result.inactividadMinutos());
        // RF-06 RN-5: la sesión dura como máximo 12 h y arranca con actividad
        var guardado = refresh.getValue();
        assertEquals(12, java.time.Duration.between(guardado.getFechaCreacion(), guardado.getFechaExpiracion()).toHours());
        assertEquals(guardado.getFechaCreacion(), guardado.getUltimaActividad());
    }

    @Test void loginCorrectoReiniciaElContador() {
        usuario.setIntentosFallidos((short) 3);
        service.login("ana", "clave1234", IP);
        assertEquals((short) 0, usuario.getIntentosFallidos());
    }

    // RN-7
    @Test void claveIncorrectaEsGenericaYCuentaFallo() {
        var ex = falla("ana", "mala");
        assertEquals(401, ex.getStatusCode().value());
        assertEquals(AuthService.MENSAJE_CREDENCIALES, ex.getReason());
        assertEquals((short) 1, usuario.getIntentosFallidos());
    }

    @Test void usuarioInexistenteRecibeElMismoMensaje() {
        var ex = falla("nadie", "mala");
        assertEquals(401, ex.getStatusCode().value());
        assertEquals(AuthService.MENSAJE_CREDENCIALES, ex.getReason());
    }

    // CA-2 / RN-5
    @Test void bloqueaAlLlegarAlMaximo() {
        for (int i = 0; i < 4; i++) assertEquals(401, falla("ana", "mala").getStatusCode().value());
        assertNull(usuario.getBloqueadoHasta());
        falla("ana", "mala");                                         // 5.º fallo
        assertTrue(usuario.getBloqueadoHasta().isAfter(OffsetDateTime.now()));
        var ex = falla("ana", "clave1234");                           // ni con la clave correcta
        assertEquals(403, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("1 minuto"), ex.getReason());
    }

    @Test void bloqueoNoCompruebaLaContrasenaNiSumaIntentos() {
        usuario.setIntentosFallidos((short) 5); usuario.setBloqueadoHasta(OffsetDateTime.now().plusMinutes(1));
        assertEquals(403, falla("ana", "mala").getStatusCode().value());
        assertEquals((short) 5, usuario.getIntentosFallidos());
        verify(jwtEncoder, never()).encode(any());
    }

    // RN-6
    @Test void alVencerElBloqueoHayOtrosIntentos() {
        usuario.setIntentosFallidos((short) 5); usuario.setBloqueadoHasta(OffsetDateTime.now().minusSeconds(1));
        assertEquals(401, falla("ana", "mala").getStatusCode().value());   // no vuelve a bloquear al primer error
        assertEquals((short) 1, usuario.getIntentosFallidos());
        assertNull(usuario.getBloqueadoHasta());
    }

    // RN-8
    @Test void usuarioInexistenteTambienSeBloquea() {
        for (int i = 0; i < 5; i++) assertEquals(401, falla("nadie", "mala").getStatusCode().value());
        var ex = falla("nadie", "mala");
        assertEquals(403, ex.getStatusCode().value());
        assertTrue(ex.getReason().startsWith("La cuenta está bloqueada temporalmente"));
    }

    // RN-9
    @Test void cuentaInactivaConClaveIncorrectaEsGenerica() {
        usuario.setEstado(Usuario.Estado.INACTIVO);
        assertEquals(AuthService.MENSAJE_CREDENCIALES, falla("ana", "mala").getReason());
        var ex = falla("ana", "clave1234");
        assertEquals(403, ex.getStatusCode().value());
        assertEquals(AuthService.MENSAJE_INACTIVA, ex.getReason());
    }

    // RN-11
    @Test void demasiadosFallosDesdeLaMismaIpDevuelve429() {
        var estricto = new LoginRateLimiter(3, Duration.ofMinutes(15), 5, Duration.ofMinutes(1), Clock.systemUTC());
        service = new AuthService(usuarioRepository, refreshRepository, jwtEncoder, ENCODER, estricto);
        ReflectionTestUtils.setField(service, "maxAttempts", 5); ReflectionTestUtils.setField(service, "lockMinutes", 1L);
        for (String u : new String[] {"a1", "a2", "a3"}) falla(u, "x");
        assertEquals(429, falla("ana", "clave1234").getStatusCode().value());
    }

    // RN-12
    @Test void bloqueoManualLargoPideContactarAlAdministrador() {
        var ex = AuthService.bloqueada(OffsetDateTime.now().plusYears(100), OffsetDateTime.now());
        assertEquals("La cuenta está bloqueada. Contacta al administrador.", ex.getReason());
    }

    // RN-2
    @Test void refreshRotaYConservaLaSesion() {
        UUID sid = UUID.randomUUID();
        RefreshToken token = new RefreshToken(); token.setUsuario(usuario); token.setTokenHash("hash"); token.setSesionId(sid);
        token.setFechaExpiracion(OffsetDateTime.now().plusDays(1));
        when(refreshRepository.findLockedByTokenHash(any())).thenReturn(Optional.of(token));
        var result = service.refresh("raw-token");
        assertTrue(token.isRevocado()); assertNotNull(result.refreshToken());
        ArgumentCaptor<RefreshToken> guardado = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshRepository, times(2)).save(guardado.capture());
        assertEquals(sid, guardado.getAllValues().get(1).getSesionId());
    }

    // RF-06 RN-4
    @Test void refreshConSesionInactivaSeRechaza() {
        UUID sid = UUID.randomUUID();
        RefreshToken token = new RefreshToken(); token.setUsuario(usuario); token.setSesionId(sid);
        token.setFechaExpiracion(OffsetDateTime.now().plusHours(5));
        token.setUltimaActividad(OffsetDateTime.now().minusMinutes(16));
        when(refreshRepository.findLockedByTokenHash(any())).thenReturn(Optional.of(token));
        var ex = assertThrows(ResponseStatusException.class, () -> service.refresh("raw-token"));
        assertEquals(401, ex.getStatusCode().value());
        assertEquals(AuthService.MENSAJE_INACTIVIDAD, ex.getReason());
        assertTrue(token.isRevocado());
        verify(refreshRepository).revokeAllBySesionId(sid);
        verify(jwtEncoder, never()).encode(any());
    }

    @Test void refreshConActividadRecienteSeRenueva() {
        RefreshToken token = new RefreshToken(); token.setUsuario(usuario); token.setSesionId(UUID.randomUUID());
        token.setFechaExpiracion(OffsetDateTime.now().plusHours(5));
        token.setUltimaActividad(OffsetDateTime.now().minusMinutes(14));
        when(refreshRepository.findLockedByTokenHash(any())).thenReturn(Optional.of(token));
        assertNotNull(service.refresh("raw-token").accessToken());
    }

    @Test void reutilizacionRevocadaRevocaLasSesionesActivas() {
        RefreshToken token = new RefreshToken(); token.setUsuario(usuario); token.setRevocado(true);
        when(refreshRepository.findLockedByTokenHash(any())).thenReturn(Optional.of(token));
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> service.refresh("raw-token")).getStatusCode().value());
        verify(refreshRepository).revokeAllByUsuarioId(1L);
    }

    // CA-3
    @Test void logoutRevocaLaSesion() {
        UUID sid = UUID.randomUUID();
        RefreshToken token = new RefreshToken(); token.setUsuario(usuario); token.setSesionId(sid);
        when(refreshRepository.findByTokenHash(any())).thenReturn(Optional.of(token));
        service.logout("raw-token");
        assertTrue(token.isRevocado());
        verify(refreshRepository).revokeAllBySesionId(sid);
    }
}
