package com.miproyecto.backend.tipografia.dto;

import com.miproyecto.backend.tipografia.model.Tipografia;
import java.util.List;

public record TipografiaAdminListadoResponse(List<Item> items, int page, int size, long totalElements, int totalPages) {
    public record Item(Long id, String nombre, String slug, String artista, String categoria,
            Tipografia.Estado estado, long totalVariantes) {}
}
