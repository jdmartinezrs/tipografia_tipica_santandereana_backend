package com.miproyecto.backend.tipografia.dto;

import java.math.BigDecimal;
import java.util.List;

/** RF-07 RN-6 · Opciones para armar los filtros del catálogo (solo de fuentes publicadas). */
public record CatalogoFiltrosResponse(List<Opcion> categorias, List<Opcion> artistas, BigDecimal precioMin, BigDecimal precioMax) {
    public record Opcion(Long id, String nombre) {}
}
