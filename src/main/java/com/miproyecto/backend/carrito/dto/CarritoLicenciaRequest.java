package com.miproyecto.backend.carrito.dto;

import jakarta.validation.constraints.NotNull;

public record CarritoLicenciaRequest(@NotNull(message = "Elige una licencia") Long licenciaId) {}
