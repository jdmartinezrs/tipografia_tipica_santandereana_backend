package com.miproyecto.backend.tipografia.dto;

import java.math.BigDecimal;
import java.util.List;

public record CatalogoListadoResponse(List<Item> items, int page, int size, long totalElements, int totalPages) {
    public record Item(Long id, String nombre, String slug, Long artistaId, String artista, String categoria,
            BigDecimal precioDesde, String previewUrl, long totalVariantes, List<Variante> variantes) {}

    public record Variante(Long id, String peso, Short grosor, String estilo, String previewUrl) {}
}
