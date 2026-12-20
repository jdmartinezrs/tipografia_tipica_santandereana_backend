package com.miproyecto.backend.auth.security;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** RF-02 · RN-8 y RN-11. */
class LoginRateLimiterTest {
    static class Reloj extends Clock {
        Instant ahora = Instant.parse("2026-12-19T10:00:00Z");
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return ahora; }
    }

    @Test void bloqueaLaIpAlSuperarElMaximoYLiberaAlTerminarLaVentana() {
        Reloj reloj = new Reloj();
        var limiter = new LoginRateLimiter(3, Duration.ofMinutes(15), 5, Duration.ofMinutes(1), reloj);
        for (int i = 0; i < 3; i++) { limiter.verificarIp("1.1.1.1"); limiter.falloIp("1.1.1.1"); }
        var ex = assertThrows(ResponseStatusException.class, () -> limiter.verificarIp("1.1.1.1"));
        assertEquals(429, ex.getStatusCode().value());
        assertDoesNotThrow(() -> limiter.verificarIp("2.2.2.2"));       // otra conexión no se ve afectada
        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(16));
        assertDoesNotThrow(() -> limiter.verificarIp("1.1.1.1"));
    }

    @Test void usuarioInexistenteSeBloqueaComoUnoReal() {
        Reloj reloj = new Reloj();
        var limiter = new LoginRateLimiter(100, Duration.ofMinutes(15), 5, Duration.ofMinutes(1), reloj);
        for (int i = 0; i < 4; i++) limiter.falloInexistente("Nadie");
        assertNull(limiter.bloqueoInexistente("nadie"));
        limiter.falloInexistente("nadie");
        assertNotNull(limiter.bloqueoInexistente("NADIE"));
        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(2));
        assertNull(limiter.bloqueoInexistente("nadie"));                // vence igual que un bloqueo real
    }
}
