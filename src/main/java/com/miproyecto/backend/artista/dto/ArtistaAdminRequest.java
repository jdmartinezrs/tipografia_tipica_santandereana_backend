package com.miproyecto.backend.artista.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** RF-10 RN-6 · Campos del formulario multipart de artista (la foto viaja aparte). */
public record ArtistaAdminRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 100, message = "El nombre no puede superar 100 caracteres") String nombre,
        @NotBlank(message = "El país es obligatorio")
        @Size(max = 100, message = "El país no puede superar 100 caracteres") String pais,
        @Size(max = 2000, message = "La biografía no puede superar 2000 caracteres") String biografia,
        Boolean quitarFoto) {
}
