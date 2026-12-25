package com.miproyecto.backend.artista.dto;

import com.miproyecto.backend.artista.model.Artista;
import java.util.List;

/** RF-10 RN-5 · {@code totalFuentes} cuenta las publicadas y las ocultas. */
public record ArtistaAdminListadoResponse(List<Item> items, int page, int size, long totalElements, int totalPages) {
    public record Item(Long id, String nombre, String pais, String fotoUrl, Artista.Estado estado, long totalFuentes) {}
}
