package com.miproyecto.backend.privacidad.model;

import com.miproyecto.backend.usuario.model.Usuario;
import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** RNF-01 RN-2 · Prueba de una aceptación o revocación. Cada cambio es una fila nueva; nunca se modifica. */
@Entity
@Table(name = "consentimiento")
public class Consentimiento {
    public enum Tipo { TRATAMIENTO, MARKETING }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "consentimiento_id") private Long consentimientoId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "usuario_id", nullable = false) private Usuario usuario;
    @Enumerated(EnumType.STRING) @Column(name = "tipo", nullable = false, length = 20) private Tipo tipo;
    @Column(name = "version_politica", nullable = false, length = 20) private String versionPolitica;
    @Column(name = "aceptado", nullable = false) private boolean aceptado;
    @Column(name = "fecha", nullable = false) private OffsetDateTime fecha;
    @Column(name = "ip", length = 45) private String ip;
    @Column(name = "user_agent", length = 255) private String userAgent;

    public Consentimiento() {}

    public Consentimiento(Usuario usuario, Tipo tipo, String versionPolitica, boolean aceptado, String ip, String userAgent) {
        this.usuario = usuario; this.tipo = tipo; this.versionPolitica = versionPolitica; this.aceptado = aceptado;
        this.fecha = OffsetDateTime.now(); this.ip = ip;
        this.userAgent = userAgent != null && userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent;
    }

    public Long getConsentimientoId() { return consentimientoId; }
    public Usuario getUsuario() { return usuario; }
    public Tipo getTipo() { return tipo; }
    public String getVersionPolitica() { return versionPolitica; }
    public boolean isAceptado() { return aceptado; }
    public OffsetDateTime getFecha() { return fecha; }
    public String getIp() { return ip; }
    public String getUserAgent() { return userAgent; }
}
