package com.miproyecto.backend.tipografia.dto;

import com.miproyecto.backend.tipografia.model.Variante;

public final class VarianteMapper {
    private VarianteMapper() {}

    public static VarianteResponse toResponse(Variante variante) {
        return new VarianteResponse(variante.getVarianteId(), variante.getPeso().getPesoId(),
                variante.getPeso().getNombre(), variante.getEstilo(), variante.getPrecio(), variante.getPreviewUrl());
    }
}
