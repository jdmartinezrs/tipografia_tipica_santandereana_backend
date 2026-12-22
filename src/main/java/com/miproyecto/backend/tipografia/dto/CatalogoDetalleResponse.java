package com.miproyecto.backend.tipografia.dto;

import java.math.BigDecimal;
import java.util.List;

/** RF-09 · Ficha de una fuente: información editorial, pesos disponibles, oferta de familia y licencias. */
public record CatalogoDetalleResponse(Long id, String nombre, String slug, String descripcion,
        String artista, ArtistaInfo artistaInfo, String categoria, BigDecimal precioFamilia,
        List<Variante> variantes, Familia familia, List<LicenciaOpcion> licencias) {
    public record ArtistaInfo(Long id, String nombre, String pais, String biografia, String fotoUrl) {}

    public record Variante(Long id, String peso, Short grosor, String estilo, BigDecimal precio, String previewUrl,
            List<String> formatos) {}

    /** Null si hay un solo peso o la fuente no tiene precio de familia. El ahorro nunca es negativo. */
    public record Familia(BigDecimal precio, BigDecimal sumaPesos, BigDecimal ahorro, int porcentajeAhorro) {}

    public record LicenciaOpcion(Long id, String tipo, String descripcion, BigDecimal precioExtra) {}
}
