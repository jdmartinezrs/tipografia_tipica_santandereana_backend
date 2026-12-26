package com.miproyecto.backend.tipografia.dto;

import com.miproyecto.backend.tipografia.model.Tipografia;
import java.math.BigDecimal;
import java.util.List;

public record TipografiaAdminDetalleResponse(Long id, String nombre, String slug, String descripcion,
        String artista, String categoria, BigDecimal precioFamilia, boolean gratuita, Tipografia.Estado estado,
        List<Variante> variantes) {
    public record Variante(Long id, String peso, Short grosor, String estilo, BigDecimal precio,
            boolean tienePreview, List<String> formatos) {}
}
