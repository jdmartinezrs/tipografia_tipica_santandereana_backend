package com.miproyecto.backend.tipografia.dto;

import com.miproyecto.backend.tipografia.model.Tipografia;

public record TipografiaEstadoResponse(Long id, String slug, Tipografia.Estado estado) {}
