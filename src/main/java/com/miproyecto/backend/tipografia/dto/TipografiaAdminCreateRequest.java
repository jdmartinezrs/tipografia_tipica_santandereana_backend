package com.miproyecto.backend.tipografia.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record TipografiaAdminCreateRequest(
        @NotBlank(message = "nombre es obligatorio")
        @Size(min = 1, max = 100, message = "nombre debe tener entre 1 y 100 caracteres")
        @Pattern(regexp = "^\\S(?:.*\\S)?$", message = "nombre no puede tener espacios al inicio o al final")
        String nombre,
        String descripcion,
        @NotNull(message = "artistaId es obligatorio") Long artistaId,
        @NotNull(message = "categoriaId es obligatorio") Long categoriaId,
        @DecimalMin(value = "0.01", message = "precioFamilia debe ser al menos 0.01")
        @Digits(integer = 10, fraction = 2, message = "precioFamilia admite máximo 10 enteros y 2 decimales")
        BigDecimal precioFamilia,
        Boolean gratuita) {
    public TipografiaAdminCreateRequest { gratuita = Boolean.TRUE.equals(gratuita); }
}
