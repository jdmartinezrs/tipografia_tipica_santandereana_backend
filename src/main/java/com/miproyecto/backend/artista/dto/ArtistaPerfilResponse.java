package com.miproyecto.backend.artista.dto;

/** RF-10 RN-2 · Datos públicos del artista; sin estado ni fechas internas. */
public record ArtistaPerfilResponse(Long id, String nombre, String pais, String biografia, String fotoUrl) {}
