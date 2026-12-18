package com.miproyecto.backend.auth.repository;

import com.miproyecto.backend.auth.model.PasswordResetToken;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PasswordResetToken t join fetch t.usuario where t.tokenHash = :tokenHash")
    Optional<PasswordResetToken> findLockedByTokenHash(String tokenHash);

    long countByUsuarioUsuarioIdAndFechaCreacionAfter(Long usuarioId, OffsetDateTime desde);

    @Modifying
    @Query("update PasswordResetToken t set t.invalidado = true where t.usuario.usuarioId = :usuarioId and t.invalidado = false and t.fechaUso is null")
    void invalidarActivosDeUsuario(Long usuarioId);

    @Modifying
    @Query("delete from PasswordResetToken t where t.fechaExpiracion < :limite")
    void eliminarExpiradosAntesDe(OffsetDateTime limite);
}
