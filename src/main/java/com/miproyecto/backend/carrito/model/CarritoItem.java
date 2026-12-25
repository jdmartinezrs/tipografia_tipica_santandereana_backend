package com.miproyecto.backend.carrito.model;

import com.miproyecto.backend.licencia.model.Licencia;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.model.Variante;
import com.miproyecto.backend.usuario.model.Usuario;
import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** RF-12 · Peso suelto o familia completa (variante nula) con su licencia. No guarda precios (RN-8). */
@Entity
@Table(name = "carrito_item")
public class CarritoItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "item_id") private Long itemId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "usuario_id", nullable = false) private Usuario usuario;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "tipografia_id", nullable = false) private Tipografia tipografia;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "variante_id") private Variante variante;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "licencia_id", nullable = false) private Licencia licencia;
    @Column(name = "fecha_agregado", nullable = false) private OffsetDateTime fechaAgregado = OffsetDateTime.now();

    protected CarritoItem() {}

    public CarritoItem(Usuario usuario, Tipografia tipografia, Variante variante, Licencia licencia) {
        this.usuario = usuario; this.tipografia = tipografia; this.variante = variante; this.licencia = licencia;
    }

    public Long getItemId() { return itemId; }
    public Usuario getUsuario() { return usuario; }
    public Tipografia getTipografia() { return tipografia; }
    public Variante getVariante() { return variante; }
    public boolean esFamilia() { return variante == null; }
    public Licencia getLicencia() { return licencia; }
    public void setLicencia(Licencia v) { licencia = v; }
    public OffsetDateTime getFechaAgregado() { return fechaAgregado; }
}
