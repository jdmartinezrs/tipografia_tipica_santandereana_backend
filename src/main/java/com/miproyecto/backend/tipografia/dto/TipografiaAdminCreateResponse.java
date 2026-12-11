package com.miproyecto.backend.tipografia.dto;

import com.miproyecto.backend.tipografia.model.Tipografia;

public record TipografiaAdminCreateResponse(Long id, String nombre, String slug, Tipografia.Estado estado) {}
