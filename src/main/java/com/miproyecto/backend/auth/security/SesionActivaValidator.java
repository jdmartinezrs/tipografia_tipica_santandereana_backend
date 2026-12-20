package com.miproyecto.backend.auth.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Un token de acceso solo vale mientras su sesión siga activa:
 * <ul>
 *   <li>RF-02 · CA-3: al cerrar sesión se revocan sus refresh tokens y el token deja de servir de inmediato.</li>
 *   <li>RF-06: tras {@code inactividad} sin peticiones (más un margen) la sesión se considera cerrada.</li>
 * </ul>
 * Cada petición válida registra actividad, como máximo una escritura por minuto y sesión.
 */
public class SesionActivaValidator implements OAuth2TokenValidator<Jwt> {
    public static final String CLAIM = "sid";
    /** Margen para que la petición de "Seguir conectado" del frontend nunca llegue justo tarde. */
    public static final Duration MARGEN = Duration.ofSeconds(30);
    static final Duration CADA_CUANTO_REGISTRAR = Duration.ofMinutes(1);
    private static final OAuth2Error SESION_CERRADA = new OAuth2Error("invalid_token", "La sesión fue cerrada", null);

    private final RefreshTokenRepository repository;
    private final Duration inactividad;
    private final Clock clock;
    private final Cache<UUID, Instant> ultimoRegistro = Caffeine.newBuilder()
            .maximumSize(100_000).expireAfterWrite(Duration.ofMinutes(5)).build();

    public SesionActivaValidator(RefreshTokenRepository repository, Duration inactividad) {
        this(repository, inactividad, Clock.systemUTC());
    }

    public SesionActivaValidator(RefreshTokenRepository repository, Duration inactividad, Clock clock) {
        this.repository = repository; this.inactividad = inactividad; this.clock = clock;
    }

    @Override public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String sid = jwt.getClaimAsString(CLAIM);
        if (sid == null) return OAuth2TokenValidatorResult.failure(SESION_CERRADA);
        UUID sesion;
        try { sesion = UUID.fromString(sid); } catch (IllegalArgumentException e) { return OAuth2TokenValidatorResult.failure(SESION_CERRADA); }
        Instant ahora = clock.instant();
        OffsetDateTime ahoraOdt = OffsetDateTime.ofInstant(ahora, ZoneOffset.UTC);
        if (!repository.sesionActiva(sesion, ahoraOdt, ahoraOdt.minus(inactividad).minus(MARGEN)))
            return OAuth2TokenValidatorResult.failure(SESION_CERRADA);
        Instant ultimo = ultimoRegistro.getIfPresent(sesion);
        if (ultimo == null || !ultimo.plus(CADA_CUANTO_REGISTRAR).isAfter(ahora)) {     // RF-06 RN-2
            repository.registrarActividad(sesion, ahoraOdt);
            ultimoRegistro.put(sesion, ahora);
        }
        return OAuth2TokenValidatorResult.success();
    }
}
