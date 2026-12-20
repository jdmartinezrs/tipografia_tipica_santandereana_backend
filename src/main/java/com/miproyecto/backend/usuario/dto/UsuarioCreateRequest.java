package com.miproyecto.backend.usuario.dto;

import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.UbicacionRequest;
import com.miproyecto.backend.usuario.model.Usuario;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UsuarioCreateRequest(
        @NotBlank @Size(max = 100) String nombre,
        @Size(max = 100) String apellidos,
        @NotBlank @Size(max = 50) String username,
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Size(min = 8, max = 72) @Pattern(regexp = "(?=.*[A-Za-z])(?=.*\\d).+", message = "La contraseña debe incluir al menos una letra y un número") String password,
        Usuario.Rol rol,
        Usuario.TipoCliente tipoCliente,
        Long ciudadId,
        @Size(max = 20) String telefono,
        /** Obligatoria en el registro público (RF-04); el administrador puede seguir usando ciudadId. */
        @Valid UbicacionRequest ubicacion,
        /** RNF-01 RN-1 · Autorización obligatoria del tratamiento de datos en el registro público. */
        Boolean aceptaTratamiento,
        /** RNF-01 RN-6 · Autorización opcional para novedades y promociones. */
        Boolean aceptaMarketing) {
    /** Compatibilidad: solicitud sin autorizaciones (la crea un administrador). */
    public UsuarioCreateRequest(String nombre, String apellidos, String username, String email, String password,
            Usuario.Rol rol, Usuario.TipoCliente tipoCliente, Long ciudadId, String telefono, UbicacionRequest ubicacion) {
        this(nombre, apellidos, username, email, password, rol, tipoCliente, ciudadId, telefono, ubicacion, null, null);
    }
}
