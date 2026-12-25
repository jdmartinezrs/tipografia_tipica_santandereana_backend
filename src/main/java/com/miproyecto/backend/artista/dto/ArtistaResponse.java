package com.miproyecto.backend.artista.dto;

import com.miproyecto.backend.artista.model.Artista;
import java.time.OffsetDateTime;

public record ArtistaResponse(
        Long artistaId,
        String nombre,
        String pais,
        String biografia,
        String fotoUrl,
        Artista.Estado estado,
        OffsetDateTime fechaRegistro) {
    public static ArtistaResponse de(Artista a) {
        return new ArtistaResponse(a.getArtistaId(), a.getNombre(), a.getPais(), a.getBiografia(), a.getFotoUrl(),
                a.getEstado(), a.getFechaRegistro());
    }
}
