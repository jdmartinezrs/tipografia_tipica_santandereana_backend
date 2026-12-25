package com.miproyecto.backend.carrito.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** RF-15 · Solo identificadores: los precios los pone el servidor. */
public record CarritoItemRequest(
        @NotNull(message = "Falta la fuente") Long tipografiaId,
        @NotNull(message = "Elige una licencia") Long licenciaId,
        @Size(max = 50, message = "Demasiados pesos en una sola petición") List<@NotNull(message = "Peso inválido") Long> varianteIds,
        Boolean familia) {
    /** Sin el campo, son pesos sueltos. */
    public CarritoItemRequest { familia = Boolean.TRUE.equals(familia); }
}
