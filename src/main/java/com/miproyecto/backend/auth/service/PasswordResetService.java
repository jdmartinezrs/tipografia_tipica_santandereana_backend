package com.miproyecto.backend.auth.service;

import com.miproyecto.backend.auth.model.PasswordResetToken;
import com.miproyecto.backend.auth.repository.PasswordResetTokenRepository;
import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import com.miproyecto.backend.notificacion.EmailService;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/** RF-03 · Recuperación de contraseña. Ver docs/specs/RF-03-recuperacion-password.md. */
@Service
public class PasswordResetService {
    public static final String MENSAJE_SOLICITUD = "Si el correo está registrado, recibirás un enlace para restablecer tu contraseña.";
    public static final String MENSAJE_ENLACE_INVALIDO = "El enlace no es válido o ha expirado. Solicita uno nuevo.";
    static final long MAX_MINUTOS_EXPIRACION = 10;

    private final UsuarioRepository usuarioRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final RefreshTokenRepository refreshRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.auth.reset-token-minutes:10}") private long tokenMinutes;
    @Value("${app.auth.reset-max-requests:3}") private int maxRequests;
    @Value("${app.auth.reset-window-minutes:15}") private long windowMinutes;
    @Value("${app.frontend.url:http://localhost:4200}") private String frontendUrl;

    public PasswordResetService(UsuarioRepository usuarioRepository, PasswordResetTokenRepository tokenRepository,
            RefreshTokenRepository refreshRepository, PasswordEncoder passwordEncoder, EmailService emailService) {
        this.usuarioRepository = usuarioRepository; this.tokenRepository = tokenRepository;
        this.refreshRepository = refreshRepository; this.passwordEncoder = passwordEncoder; this.emailService = emailService;
    }

    /** RN-1: la expiración nunca puede superar 10 minutos. */
    @PostConstruct
    void validarConfiguracion() {
        if (tokenMinutes < 1 || tokenMinutes > MAX_MINUTOS_EXPIRACION)
            throw new IllegalStateException("app.auth.reset-token-minutes debe estar entre 1 y " + MAX_MINUTOS_EXPIRACION);
    }

    /** Siempre termina sin error para no revelar si el correo existe (RN-4). */
    @Transactional
    public void solicitar(String email) {
        String normalizado = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(normalizado).orElse(null);
        if (usuario == null || usuario.getEstado() != Usuario.Estado.ACTIVO) return;          // RN-5
        OffsetDateTime ahora = OffsetDateTime.now();
        long recientes = tokenRepository.countByUsuarioUsuarioIdAndFechaCreacionAfter(
                usuario.getUsuarioId(), ahora.minusMinutes(windowMinutes));
        if (recientes >= maxRequests) return;                                                  // RN-6

        tokenRepository.invalidarActivosDeUsuario(usuario.getUsuarioId());                    // RN-3
        String tokenEnClaro = generarToken();
        PasswordResetToken token = new PasswordResetToken();
        token.setUsuario(usuario); token.setTokenHash(sha256(tokenEnClaro));                   // RN-9
        token.setFechaCreacion(ahora); token.setFechaExpiracion(ahora.plusMinutes(tokenMinutes)); token.setInvalidado(false);
        tokenRepository.save(token);

        String enlace = frontendUrl.replaceAll("/+$", "") + "/auth/restablecer-password?token=" + tokenEnClaro;
        String destinatario = usuario.getEmail(), nombre = usuario.getNombre();
        despuesDelCommit(() -> emailService.enviarEnlaceRecuperacion(destinatario, nombre, enlace));
    }

    @Transactional(readOnly = true)
    public void validar(String tokenEnClaro) {
        tokenRepository.findByTokenHash(sha256(tokenEnClaro))
                .filter(t -> t.esValido(OffsetDateTime.now()))
                .orElseThrow(PasswordResetService::enlaceInvalido);
    }

    @Transactional
    public void restablecer(String tokenEnClaro, String passwordNueva) {
        OffsetDateTime ahora = OffsetDateTime.now();
        PasswordResetToken token = tokenRepository.findLockedByTokenHash(sha256(tokenEnClaro))
                .filter(t -> t.esValido(ahora))
                .orElseThrow(PasswordResetService::enlaceInvalido);
        Usuario usuario = token.getUsuario();
        usuario.setPasswordHash(passwordEncoder.encode(passwordNueva));
        usuario.setIntentosFallidos((short) 0); usuario.setBloqueadoHasta(null);               // RN-8
        usuarioRepository.save(usuario);

        token.setFechaUso(ahora);                                                              // RN-2
        tokenRepository.save(token);
        tokenRepository.invalidarActivosDeUsuario(usuario.getUsuarioId());
        refreshRepository.revokeAllByUsuarioId(usuario.getUsuarioId());                        // RN-8

        String destinatario = usuario.getEmail(), nombre = usuario.getNombre();
        despuesDelCommit(() -> emailService.enviarAvisoCambioPassword(destinatario, nombre)); // RN-10
    }

    private static ResponseStatusException enlaceInvalido() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, MENSAJE_ENLACE_INVALIDO);
    }

    /** El correo sale solo si la transacción se confirma; sin transacción activa (pruebas) se envía de inmediato. */
    private static void despuesDelCommit(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { accion.run(); }
            });
        } else {
            accion.run();
        }
    }

    private String generarToken() {
        byte[] bytes = new byte[32]; secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("SHA-256 no disponible", e); }
    }
}
