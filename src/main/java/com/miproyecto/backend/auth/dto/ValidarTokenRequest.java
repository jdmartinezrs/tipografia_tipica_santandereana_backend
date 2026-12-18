package com.miproyecto.backend.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ValidarTokenRequest(@NotBlank(message = "El token es obligatorio") @Size(max = 200) String token) {
}
