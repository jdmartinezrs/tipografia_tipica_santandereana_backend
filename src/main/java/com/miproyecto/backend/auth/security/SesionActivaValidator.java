package com.miproyecto.backend.auth.security;

import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * RF-02 · CA-3: un token de acceso solo vale mientras su sesión siga activa.
 * Al cerrar sesión se revocan los refresh tokens de la sesión y este token deja de servir de inmediato.
 */
public class SesionActivaValidator implements OAuth2TokenValidator<Jwt> {
    public static final String CLAIM = "sid";
    private static final OAuth2Error SESION_CERRADA = new OAuth2Error("invalid_token", "La sesión fue cerrada", null);
    private final RefreshTokenRepository repository;

    public SesionActivaValidator(RefreshTokenRepository repository) { this.repository = repository; }

    @Override public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String sid = jwt.getClaimAsString(CLAIM);
        if (sid == null) return OAuth2TokenValidatorResult.failure(SESION_CERRADA);
        UUID sesion;
        try { sesion = UUID.fromString(sid); } catch (IllegalArgumentException e) { return OAuth2TokenValidatorResult.failure(SESION_CERRADA); }
        return repository.existsBySesionIdAndRevocadoFalseAndFechaExpiracionAfter(sesion, OffsetDateTime.now())
                ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(SESION_CERRADA);
    }
}
