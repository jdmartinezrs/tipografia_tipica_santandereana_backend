package com.miproyecto.backend.tipografia.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

/** Precios de una fuente · {@code pesos} trae solo los que cambian; {@code precioFamilia} nulo quita la oferta de familia. */
public record TipografiaPreciosRequest(
        @NotNull(message = "pesos es obligatorio") List<@NotNull(message = "Peso no válido") @Valid Peso> pesos,
        @DecimalMin(value = "0.01", message = "El precio de la familia debe ser de al menos 0.01")
        @Digits(integer = 10, fraction = 2, message = "El precio de la familia admite máximo 10 enteros y 2 decimales")
        BigDecimal precioFamilia) {
    public record Peso(
            @NotNull(message = "Peso no válido") Long id,
            @NotNull(message = "Indica el precio de cada peso") @DecimalMin(value = "0.01", message = "El precio debe ser de al menos 0.01")
            @Digits(integer = 10, fraction = 2, message = "El precio admite máximo 10 enteros y 2 decimales") BigDecimal precio) {}
}
