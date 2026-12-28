package com.miproyecto.backend.compra.dto;

import com.miproyecto.backend.compra.model.Compra;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** RF-16 · {@code urlPago} solo viene al crear una compra que hay que pagar en la pasarela. */
public record CompraResponse(Long id, String referencia, Compra.Estado estado, BigDecimal total, Compra.MetodoPago metodoPago,
        OffsetDateTime fecha, List<Linea> items, String cupon, BigDecimal descuento, String urlPago) {
    /** {@code peso} nulo = familia completa. {@code subtotal} antes del cupón. */
    public record Linea(String nombre, String peso, String licencia, BigDecimal subtotal) {}
}
