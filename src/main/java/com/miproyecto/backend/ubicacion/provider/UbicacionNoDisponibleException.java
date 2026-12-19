package com.miproyecto.backend.ubicacion.provider;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class UbicacionNoDisponibleException extends ResponseStatusException {
    public static final String MENSAJE = "La información de ubicación no está disponible en este momento. Inténtalo más tarde.";
    public UbicacionNoDisponibleException(Throwable causa) { super(HttpStatus.SERVICE_UNAVAILABLE, MENSAJE, causa); }
}
