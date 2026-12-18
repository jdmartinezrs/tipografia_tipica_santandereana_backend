package com.miproyecto.backend.auth.model;

import com.miproyecto.backend.usuario.model.Usuario;
import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** Token de recuperación de contraseña (RF-03). Solo se guarda el hash SHA-256 del token. */
@Entity
@Table(name = "password_reset_token")
public class PasswordResetToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "password_reset_token_id") private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "usuario_id", nullable = false) private Usuario usuario;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64) private String tokenHash;
    @Column(name = "fecha_creacion", nullable = false) private OffsetDateTime fechaCreacion;
    @Column(name = "fecha_expiracion", nullable = false) private OffsetDateTime fechaExpiracion;
    @Column(name = "fecha_uso") private OffsetDateTime fechaUso;
    @Column(name = "invalidado", nullable = false) private boolean invalidado;

    /** Vigente = sin usar, sin invalidar y sin expirar. */
    public boolean esValido(OffsetDateTime ahora) {
        return fechaUso == null && !invalidado && fechaExpiracion.isAfter(ahora);
    }

    public Long getId() { return id; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
    public OffsetDateTime getFechaCreacion() { return fechaCreacion; }
    public void setFechaCreacion(OffsetDateTime fechaCreacion) { this.fechaCreacion = fechaCreacion; }
    public OffsetDateTime getFechaExpiracion() { return fechaExpiracion; }
    public void setFechaExpiracion(OffsetDateTime fechaExpiracion) { this.fechaExpiracion = fechaExpiracion; }
    public OffsetDateTime getFechaUso() { return fechaUso; }
    public void setFechaUso(OffsetDateTime fechaUso) { this.fechaUso = fechaUso; }
    public boolean isInvalidado() { return invalidado; }
    public void setInvalidado(boolean invalidado) { this.invalidado = invalidado; }
}
