package com.miproyecto.backend.compra.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public final class CompraRequests {
    /** Formato de los ids de transacción de Wompi. */
    public static final String TRANSACCION = "[A-Za-z0-9-]{1,100}";
    private CompraRequests() {}

    /** RN-2 · {@code total} es el que vio el cliente: solo se compara, nunca se cobra. */
    public record Iniciar(@NotNull(message = "Indica el total que se mostró") BigDecimal total) {}

    /** El id se usa en la consulta a Wompi, así que solo admite su formato. */
    public record Confirmar(@NotNull(message = "Falta la transacción")
            @Pattern(regexp = TRANSACCION, message = "La transacción no es válida") String transaccionId) {}
}
