package com.miproyecto.backend.tipografia.dto;

import com.miproyecto.backend.tipografia.model.Estilo;
import java.math.BigDecimal;

public record VarianteResponse(
        Long varianteId,
        Long pesoId,
        String peso,
        Estilo estilo,
        BigDecimal precio,
        String previewUrl) {
}
