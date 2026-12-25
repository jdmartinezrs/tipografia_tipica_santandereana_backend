package com.miproyecto.backend.artista.dto;

import com.miproyecto.backend.artista.model.Artista;
import jakarta.validation.constraints.NotNull;

public record ArtistaEstadoRequest(@NotNull(message = "estado es obligatorio") Artista.Estado estado) {}
