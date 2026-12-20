package com.miproyecto.backend.auth.service;

import com.miproyecto.backend.auth.dto.TokenResponse;
import com.miproyecto.backend.auth.model.RefreshToken;
import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import com.miproyecto.backend.auth.security.LoginRateLimiter;
import com.miproyecto.backend.auth.security.SesionActivaValidator;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    public static final String MENSAJE_CREDENCIALES = "Usuario o contraseña incorrectos.";
    public static final String MENSAJE_INACTIVIDAD = "Tu sesión se cerró por inactividad. Inicia sesión de nuevo.";
    public static final String MENSAJE_INACTIVA = "La cuenta está inactiva. Contacta al administrador.";
    private final UsuarioRepository usuarioRepository;
    private final RefreshTokenRepository refreshRepository;
    private final JwtEncoder jwtEncoder;
    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter limiter;
    /** Hash de una clave aleatoria: comparar contra él iguala el tiempo de respuesta cuando el usuario no existe. */
    private final String hashFicticio;
    private final SecureRandom secureRandom = new SecureRandom();
    @Value("${app.jwt.access-token-minutes:15}") private long accessMinutes;
    @Value("${app.jwt.refresh-token-hours:12}") private long refreshHours;
    @Value("${app.auth.idle-minutes:15}") private long idleMinutes;
    @Value("${app.auth.max-failed-attempts:5}") private int maxAttempts;
    @Value("${app.auth.lock-minutes:1}") private long lockMinutes;
    public AuthService(UsuarioRepository usuarioRepository, RefreshTokenRepository refreshRepository, JwtEncoder jwtEncoder,
            PasswordEncoder passwordEncoder, LoginRateLimiter limiter) {
        this.usuarioRepository = usuarioRepository; this.refreshRepository = refreshRepository; this.jwtEncoder = jwtEncoder;
        this.passwordEncoder = passwordEncoder; this.limiter = limiter;
        this.hashFicticio = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * RF-02 · Inicio de sesión. Todas las credenciales inválidas responden igual (RN-7), el contador se actualiza
     * con la fila bloqueada (RN-10) y al vencer un bloqueo se dispone de nuevo de todos los intentos (RN-6).
     */
    @Transactional(noRollbackFor = ResponseStatusException.class) public TokenResponse login(String username, String password, String ip) {
        limiter.verificarIp(ip);                                                              // RN-11
        String nombre = username == null ? "" : username.trim();
        Usuario usuario = usuarioRepository.findForUpdateByUsername(nombre).orElse(null);
        OffsetDateTime ahora = OffsetDateTime.now();

        if (usuario == null) {
            Instant fin = limiter.bloqueoInexistente(nombre);                                // RN-8
            if (fin != null) throw bloqueada(OffsetDateTime.ofInstant(fin, ahora.getOffset()), ahora);
            passwordEncoder.matches(password, hashFicticio);                                  // mismo costo que un usuario real
            limiter.falloInexistente(nombre); limiter.falloIp(ip);
            throw credencialesInvalidas();
        }
        if (usuario.getBloqueadoHasta() != null) {
            if (usuario.getBloqueadoHasta().isAfter(ahora)) throw bloqueada(usuario.getBloqueadoHasta(), ahora);   // RN-5
            usuario.setBloqueadoHasta(null); usuario.setIntentosFallidos((short) 0);         // RN-6
        }
        if (!passwordEncoder.matches(password, usuario.getPasswordHash())) {
            registrarFallo(usuario, ahora); limiter.falloIp(ip);
            throw credencialesInvalidas();
        }
        if (usuario.getEstado() != Usuario.Estado.ACTIVO)                                    // RN-9: solo con clave correcta
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, MENSAJE_INACTIVA);
        usuario.setIntentosFallidos((short) 0); usuario.setBloqueadoHasta(null);
        usuarioRepository.save(usuario);
        return emitir(usuario, UUID.randomUUID());
    }
    @Transactional(noRollbackFor = ResponseStatusException.class) public TokenResponse refresh(String rawToken) {
        String hash = sha256(rawToken);
        RefreshToken token = refreshRepository.findLockedByTokenHash(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token inválido"));
        Usuario usuario = token.getUsuario();
        if (token.isRevocado()) {
            refreshRepository.revokeAllByUsuarioId(usuario.getUsuarioId());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token reutilizado; sesiones revocadas");
        }
        if (!token.getFechaExpiracion().isAfter(OffsetDateTime.now())) {
            token.setRevocado(true); refreshRepository.save(token);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token expirado");
        }
        // RF-06 RN-4: una sesión inactiva no se renueva; se cierra.
        if (token.actividadEfectiva() != null && token.actividadEfectiva()
                .isBefore(OffsetDateTime.now().minusMinutes(idleMinutes).minus(SesionActivaValidator.MARGEN))) {
            token.setRevocado(true); refreshRepository.save(token);
            if (token.getSesionId() != null) refreshRepository.revokeAllBySesionId(token.getSesionId());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, MENSAJE_INACTIVIDAD);
        }
        token.setRevocado(true); refreshRepository.save(token);
        return emitir(usuario, token.getSesionId() != null ? token.getSesionId() : UUID.randomUUID());   // RN-2
    }
    /** RF-02 · CA-3: revoca la sesión completa; su token de acceso deja de valer de inmediato. */
    @Transactional public void logout(String rawToken) {
        refreshRepository.findByTokenHash(sha256(rawToken)).ifPresent(token -> {
            token.setRevocado(true); refreshRepository.save(token);
            if (token.getSesionId() != null) refreshRepository.revokeAllBySesionId(token.getSesionId());
        });
    }
    @Transactional public void logoutAll(Long usuarioId) { refreshRepository.revokeAllByUsuarioId(usuarioId); }
    private void registrarFallo(Usuario usuario, OffsetDateTime ahora) {
        int count = Math.min(Short.MAX_VALUE, usuario.getIntentosFallidos() + 1);
        usuario.setIntentosFallidos((short) count);
        if (count >= maxAttempts) usuario.setBloqueadoHasta(ahora.plusMinutes(lockMinutes));
        usuarioRepository.save(usuario);
    }
    private static ResponseStatusException credencialesInvalidas() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, MENSAJE_CREDENCIALES);
    }
    /** RN-12: minutos restantes reales; un bloqueo manual largo pide contactar al administrador. */
    static ResponseStatusException bloqueada(OffsetDateTime hasta, OffsetDateTime ahora) {
        long segundos = Math.max(1, Duration.between(ahora, hasta).getSeconds());
        if (segundos > Duration.ofDays(1).getSeconds())
            return new ResponseStatusException(HttpStatus.FORBIDDEN, "La cuenta está bloqueada. Contacta al administrador.");
        long minutos = (segundos + 59) / 60;
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "La cuenta está bloqueada temporalmente por intentos fallidos. Intenta de nuevo en "
                + minutos + (minutos == 1 ? " minuto." : " minutos."));
    }
    private TokenResponse emitir(Usuario usuario, UUID sesionId) {
        OffsetDateTime now = OffsetDateTime.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("tipografia-api").issuedAt(now.toInstant())
                .expiresAt(now.plusMinutes(accessMinutes).toInstant()).subject(usuario.getUsername())
                .claim("id", usuario.getUsuarioId()).claim("roles", java.util.List.of(usuario.getRol().name()))
                .claim(SesionActivaValidator.CLAIM, sesionId.toString()).build();
        String access = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        byte[] random = new byte[64]; secureRandom.nextBytes(random);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        RefreshToken entity = new RefreshToken(); entity.setUsuario(usuario); entity.setTokenHash(sha256(refresh));
        entity.setFechaCreacion(now); entity.setFechaExpiracion(now.plusHours(refreshHours)); entity.setRevocado(false);   // RF-06 RN-5
        entity.setUltimaActividad(now);
        entity.setSesionId(sesionId);
        refreshRepository.save(entity);
        return new TokenResponse(access, refresh, "Bearer", accessMinutes * 60, idleMinutes);
    }
    private String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("SHA-256 no disponible", e); }
    }
}
