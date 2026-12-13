package com.miproyecto.backend.tipografia.dto;

import java.math.BigDecimal;
import java.util.List;

public record CatalogoDetalleResponse(Long id, String nombre, String slug, String descripcion,
        String artista, String categoria, BigDecimal precioFamilia, List<Variante> variantes) {
    public record Variante(Long id, String peso, Short grosor, String estilo, BigDecimal precio, String previewUrl) {}
}
