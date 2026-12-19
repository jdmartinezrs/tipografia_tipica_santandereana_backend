package com.miproyecto.backend.usuario.dto;

import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.UbicacionRequest;
import com.miproyecto.backend.usuario.model.Usuario;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * Edición parcial del propio perfil (RF-04): todos los campos son opcionales y null significa "sin cambios".
 * {@code passwordActual} solo se exige si cambia el correo.
 */
public record UsuarioMeUpdateRequest(
        @Size(max = 100) String nombre,
        @Size(max = 100) String apellidos,
        @Email(message = "El correo no tiene un formato válido") @Size(max = 150) String email,
        Usuario.TipoCliente tipoCliente,
        @Size(max = 20) String telefono,
        @Valid UbicacionRequest ubicacion,
        @Size(max = 72) String passwordActual) {
}
