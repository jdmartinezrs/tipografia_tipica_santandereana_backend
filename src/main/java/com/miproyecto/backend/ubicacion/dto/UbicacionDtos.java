package com.miproyecto.backend.ubicacion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** DTOs de ubicación (RF-04). Los códigos son los de la API externa (CountryStateCity). */
public final class UbicacionDtos {
    private UbicacionDtos() {}

    public record PaisResponse(String iso2, String nombre, String indicativo) {}
    public record DepartamentoResponse(String iso, String nombre) {}
    public record CiudadResponse(long id, String nombre) {}

    /** Ubicación elegida por el usuario: la coherencia país → departamento → ciudad la valida el backend. */
    public record UbicacionRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z]{2}", message = "El país no es válido") String paisIso2,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9]{1,10}", message = "El departamento no es válido") String departamentoIso,
            @NotNull(message = "Selecciona una ciudad") Long ciudadId) {}

    /** Ubicación guardada del usuario, con los códigos externos para precargar los desplegables. */
    public record UbicacionResponse(PaisResponse pais, DepartamentoResponse departamento, CiudadResponse ciudad) {}
}
