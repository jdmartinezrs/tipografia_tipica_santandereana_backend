package com.miproyecto.backend.tipografia.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Fuentes gratuitas RN-5 · Los precios solo se usan al quitar la marca. */
public record TipografiaGratuitaRequest(
        @NotNull(message = "gratuita es obligatorio") Boolean gratuita,
        @DecimalMin(value = "0.01", message = "precio debe ser al menos 0.01")
        @Digits(integer = 10, fraction = 2, message = "precio admite máximo 10 enteros y 2 decimales")
        BigDecimal precio,
        @DecimalMin(value = "0.01", message = "precioFamilia debe ser al menos 0.01")
        @Digits(integer = 10, fraction = 2, message = "precioFamilia admite máximo 10 enteros y 2 decimales")
        BigDecimal precioFamilia) {}
