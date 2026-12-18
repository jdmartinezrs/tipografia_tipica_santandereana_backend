package com.miproyecto.backend.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Misma regla de contraseña que CambioPasswordRequest (RN-7). */
public record RestablecerPasswordRequest(
        @NotBlank(message = "El token es obligatorio") @Size(max = 200) String token,
        @NotBlank @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
        @Pattern(regexp = "(?=.*[A-Za-z])(?=.*\\d).+", message = "La contraseña debe incluir al menos una letra y un número") String passwordNueva) {
}
