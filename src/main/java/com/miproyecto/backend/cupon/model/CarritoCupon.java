package com.miproyecto.backend.cupon.model;

import jakarta.persistence.*;

/** RF-19 RN-3 · El cupón puesto en el carrito de un cliente: como máximo uno. */
@Entity
@Table(name = "carrito_cupon")
public class CarritoCupon {
    @Id @Column(name = "usuario_id") private Long usuarioId;
    @Column(name = "cupon_id", nullable = false) private Long cuponId;

    protected CarritoCupon() {}
    public CarritoCupon(Long usuarioId, Long cuponId) { this.usuarioId = usuarioId; this.cuponId = cuponId; }
    public Long getUsuarioId() { return usuarioId; }
    public Long getCuponId() { return cuponId; }
}
