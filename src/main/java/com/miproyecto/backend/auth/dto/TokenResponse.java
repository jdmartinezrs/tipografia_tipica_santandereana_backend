package com.miproyecto.backend.auth.dto;

/**
 * @param inactividadMinutos RF-06 · Minutos sin actividad tras los que el backend cierra la sesión;
 *                           el frontend usa este mismo valor para avisar y cerrar a tiempo.
 */
public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn, long inactividadMinutos) {}
