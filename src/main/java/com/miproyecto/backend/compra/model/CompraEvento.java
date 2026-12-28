package com.miproyecto.backend.compra.model;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** RF-17 · Fila del historial de una compra. No tiene setters: el historial solo crece (RN-4). */
@Entity
@Table(name = "compra_evento")
public class CompraEvento {
    public enum Origen { TIENDA, WEBHOOK, REGRESO, REVISION, MIGRACION }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "evento_id") private Long eventoId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "compra_id", nullable = false, updatable = false) private Compra compra;
    @Column(name = "fecha", nullable = false, updatable = false) private OffsetDateTime fecha = OffsetDateTime.now();
    @Enumerated(EnumType.STRING) @Column(name = "estado_anterior", length = 10, updatable = false) private Compra.Estado estadoAnterior;
    @Enumerated(EnumType.STRING) @Column(name = "estado_nuevo", nullable = false, length = 10, updatable = false) private Compra.Estado estadoNuevo;
    @Enumerated(EnumType.STRING) @Column(name = "origen", nullable = false, length = 10, updatable = false) private Origen origen;
    @Column(name = "transaccion_id", length = 100, updatable = false) private String transaccionId;
    @Column(name = "estado_pasarela", length = 20, updatable = false) private String estadoPasarela;
    @Column(name = "motivo", length = 150, updatable = false) private String motivo;

    protected CompraEvento() {}

    public CompraEvento(Compra compra, Compra.Estado anterior, Origen origen, String transaccionId, String estadoPasarela, String motivo) {
        this.compra = compra; this.estadoAnterior = anterior; this.estadoNuevo = compra.getEstado(); this.origen = origen;
        this.transaccionId = transaccionId; this.estadoPasarela = estadoPasarela; this.motivo = motivo;
    }

    public Compra getCompra() { return compra; }
    public OffsetDateTime getFecha() { return fecha; }
    public Compra.Estado getEstadoAnterior() { return estadoAnterior; }
    public Compra.Estado getEstadoNuevo() { return estadoNuevo; }
    public Origen getOrigen() { return origen; }
    public String getTransaccionId() { return transaccionId; }
    public String getEstadoPasarela() { return estadoPasarela; }
    public String getMotivo() { return motivo; }
}
