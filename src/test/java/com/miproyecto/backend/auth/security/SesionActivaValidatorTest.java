package com.miproyecto.backend.auth.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.mockito.ArgumentCaptor;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

/** RF-02 · CA-3: tras cerrar sesión, el token de acceso ya no se acepta. */
class SesionActivaValidatorTest {
    RefreshTokenRepository repo = mock(RefreshTokenRepository.class);
    SesionActivaValidator validator = new SesionActivaValidator(repo, Duration.ofMinutes(15));

    static Jwt token(String sid) {
        var b = Jwt.withTokenValue("t").header("alg", "HS256").subject("ana");
        if (sid != null) b.claim("sid", sid);
        return b.build();
    }

    @Test void aceptaSesionActiva() {
        UUID sid = UUID.randomUUID();
        when(repo.sesionActiva(eq(sid), any(), any())).thenReturn(true);
        assertFalse(validator.validate(token(sid.toString())).hasErrors());
    }

    @Test void rechazaSesionCerrada() {
        assertTrue(validator.validate(token(UUID.randomUUID().toString())).hasErrors());
    }

    @Test void rechazaTokenSinSesionOConSesionMalformada() {
        assertTrue(validator.validate(token(null)).hasErrors());
        assertTrue(validator.validate(token("no-es-uuid")).hasErrors());
        verifyNoInteractions(repo);
    }

    /** El decodificador real de la app rechaza el token en cuanto la sesión se cierra. */
    @Test void elDecodificadorRechazaElTokenTrasCerrarSesion() {
        var config = new com.miproyecto.backend.config.SecurityConfig();
        var key = config.jwtSecretKey("clave-de-prueba-solo-para-tests-con-mas-de-32-bytes!");
        var encoder = config.jwtEncoder(key);
        var decoder = config.jwtDecoder(key, repo, 15);
        UUID sid = UUID.randomUUID();
        var claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder().issuer("tipografia-api").subject("ana")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(900)).claim("sid", sid.toString()).build();
        String jwt = encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(
                org.springframework.security.oauth2.jwt.JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(), claims)).getTokenValue();

        when(repo.sesionActiva(eq(sid), any(), any())).thenReturn(true);
        assertEquals("ana", decoder.decode(jwt).getSubject());
        when(repo.sesionActiva(eq(sid), any(), any())).thenReturn(false);   // logout
        assertThrows(org.springframework.security.oauth2.jwt.JwtValidationException.class, () -> decoder.decode(jwt));
    }

    // RF-06 · CA-1: el límite que se consulta es "ahora - 15 min - margen"
    @Test void rechazaSesionInactiva() {
        Instant ahora = Instant.parse("2026-12-20T10:00:00Z");
        var v = new SesionActivaValidator(repo, Duration.ofMinutes(15), Clock.fixed(ahora, ZoneOffset.UTC));
        UUID sid = UUID.randomUUID();
        ArgumentCaptor<OffsetDateTime> limite = ArgumentCaptor.forClass(OffsetDateTime.class);
        when(repo.sesionActiva(eq(sid), any(), limite.capture())).thenReturn(false);
        assertTrue(v.validate(token(sid.toString())).hasErrors());
        assertEquals(OffsetDateTime.ofInstant(ahora, ZoneOffset.UTC).minusMinutes(15).minus(SesionActivaValidator.MARGEN), limite.getValue());
        verify(repo, never()).registrarActividad(any(), any());
    }

    // RF-06 RN-2
    @Test void registraActividadComoMaximoUnaVezPorMinuto() {
        class Reloj extends Clock {
            Instant ahora = Instant.parse("2026-12-20T10:00:00Z");
            @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId z) { return this; }
            @Override public Instant instant() { return ahora; }
        }
        Reloj reloj = new Reloj();
        var v = new SesionActivaValidator(repo, Duration.ofMinutes(15), reloj);
        UUID sid = UUID.randomUUID();
        when(repo.sesionActiva(eq(sid), any(), any())).thenReturn(true);
        v.validate(token(sid.toString()));
        reloj.ahora = reloj.ahora.plusSeconds(30);
        v.validate(token(sid.toString()));
        verify(repo, times(1)).registrarActividad(eq(sid), any());
        reloj.ahora = reloj.ahora.plusSeconds(31);
        v.validate(token(sid.toString()));
        verify(repo, times(2)).registrarActividad(eq(sid), any());
    }
}
