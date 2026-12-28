package com.miproyecto.backend.descarga.dto;

import com.miproyecto.backend.compra.model.Compra.MetodoPago;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** RF-23 · Una compra pagada. {@code subtotal} de cada fuente es antes del cupón, como en RF-16. */
public record MisFuentesResponse(Long id, String referencia, OffsetDateTime fecha, MetodoPago metodoPago, BigDecimal total,
        String cupon, BigDecimal descuento, List<Fuente> fuentes) {

    /** {@code id} es el del detalle: identifica qué se compró. {@code pesosNuevos}: agregados a la familia después y no comprados. */
    public record Fuente(Long id, String nombre, String slug, String artista, boolean enCatalogo, boolean familia, String licencia,
            BigDecimal subtotal, int pesosNuevos, List<Peso> pesos) {}

    public record Peso(Long id, String peso, Short grosor, String estilo, String previewUrl, List<Archivo> archivos) {}

    public record Archivo(Long id, String formato, String nombre) {}
}
