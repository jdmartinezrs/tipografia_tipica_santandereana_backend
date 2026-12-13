package com.miproyecto.backend.tipografia.dto;

import com.miproyecto.backend.tipografia.model.Tipografia;
import jakarta.validation.constraints.NotNull;

public record TipografiaEstadoRequest(@NotNull(message = "estado es obligatorio") Tipografia.Estado estado) {}
