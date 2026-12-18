package com.miproyecto.backend.auth.service;

import com.miproyecto.backend.auth.repository.PasswordResetTokenRepository;
import java.time.OffsetDateTime;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Borra tokens de recuperación con más de 24 h de expirados. */
@Component
public class PasswordResetTokenCleanup {
    private final PasswordResetTokenRepository repository;
    public PasswordResetTokenCleanup(PasswordResetTokenRepository repository) { this.repository = repository; }
    @Scheduled(fixedDelayString = "${app.auth.cleanup-delay-ms:3600000}")
    @Transactional public void eliminarExpirados() { repository.eliminarExpiradosAntesDe(OffsetDateTime.now().minusHours(24)); }
}
