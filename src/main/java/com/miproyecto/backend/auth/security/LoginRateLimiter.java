package com.miproyecto.backend.auth.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * RF-02 · Frenos en memoria contra fuerza bruta:
 * <ul>
 *   <li>RN-11: fallos por conexión (IP) en una ventana fija → 429.</li>
 *   <li>RN-8: fallos contra usuarios que no existen, para bloquearlos igual que a uno real y no revelar cuáles existen.</li>
 * </ul>
 * Es por instancia: con varias réplicas habría que moverlo a un almacén compartido (p. ej. Redis).
 */
@Component
public class LoginRateLimiter {
    public static final String MENSAJE_IP = "Demasiados intentos desde esta conexión. Intenta más tarde.";
    private record Ventana(Instant inicio, int fallos) {}

    private final Cache<String, Ventana> porIp;
    private final Cache<String, Ventana> inexistentes;
    private final int maxIp, maxCuenta;
    private final Duration ventanaIp, bloqueo;
    private final Clock clock;

    @Autowired
    public LoginRateLimiter(@Value("${app.auth.ip-max-failures:20}") int maxIp,
            @Value("${app.auth.ip-window-minutes:15}") long ventanaIpMin,
            @Value("${app.auth.max-failed-attempts:5}") int maxCuenta,
            @Value("${app.auth.lock-minutes:1}") long bloqueoMin) {
        this(maxIp, Duration.ofMinutes(ventanaIpMin), maxCuenta, Duration.ofMinutes(bloqueoMin), Clock.systemUTC());
    }

    public LoginRateLimiter(int maxIp, Duration ventanaIp, int maxCuenta, Duration bloqueo, Clock clock) {
        this.maxIp = maxIp; this.ventanaIp = ventanaIp; this.maxCuenta = maxCuenta; this.bloqueo = bloqueo; this.clock = clock;
        this.porIp = Caffeine.newBuilder().maximumSize(100_000).expireAfterWrite(ventanaIp).build();
        this.inexistentes = Caffeine.newBuilder().maximumSize(100_000).expireAfterWrite(bloqueo.plus(Duration.ofHours(1))).build();
    }

    /** Rechaza con 429 si la conexión ya superó el máximo de fallos de la ventana. */
    public void verificarIp(String ip) {
        Ventana v = vigente(porIp, ip, ventanaIp);
        if (v != null && v.fallos() >= maxIp) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, MENSAJE_IP);
    }

    public void falloIp(String ip) { sumar(porIp, ip, ventanaIp); }

    /** Devuelve el fin del bloqueo simulado de un usuario inexistente, o null si no está "bloqueado". */
    public Instant bloqueoInexistente(String username) {
        Ventana v = inexistentes.getIfPresent(clave(username));
        if (v == null || v.fallos() < maxCuenta) return null;
        Instant fin = v.inicio().plus(bloqueo);
        if (!fin.isAfter(clock.instant())) { inexistentes.invalidate(clave(username)); return null; }
        return fin;
    }

    /** Cuenta un fallo contra un usuario inexistente; al llegar al máximo arranca el bloqueo simulado. */
    public void falloInexistente(String username) {
        inexistentes.asMap().compute(clave(username), (k, v) -> {
            int fallos = v == null ? 1 : v.fallos() + 1;
            return new Ventana(fallos >= maxCuenta ? clock.instant() : (v == null ? clock.instant() : v.inicio()), fallos);
        });
    }

    private Ventana vigente(Cache<String, Ventana> cache, String clave, Duration ventana) {
        Ventana v = cache.getIfPresent(clave);
        if (v != null && !v.inicio().plus(ventana).isAfter(clock.instant())) { cache.invalidate(clave); return null; }
        return v;
    }

    private void sumar(Cache<String, Ventana> cache, String clave, Duration ventana) {
        Instant ahora = clock.instant();
        cache.asMap().compute(clave, (k, v) -> v == null || !v.inicio().plus(ventana).isAfter(ahora)
                ? new Ventana(ahora, 1) : new Ventana(v.inicio(), v.fallos() + 1));
    }

    private static String clave(String username) { return username.trim().toLowerCase(Locale.ROOT); }
}
