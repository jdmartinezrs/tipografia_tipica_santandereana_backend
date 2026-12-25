package com.miproyecto.backend.artista.controller;

import com.miproyecto.backend.artista.dto.ArtistaPerfilResponse;
import com.miproyecto.backend.artista.service.ArtistaService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** RF-10 · Perfil público del artista; sus fuentes se piden a /api/catalogo/tipografias?artistaId=. */
@RestController
@RequestMapping("/api/catalogo/artistas")
public class PerfilArtistaController {
    private final ArtistaService service;

    public PerfilArtistaController(ArtistaService service) { this.service = service; }

    @GetMapping("/{id}")
    public ArtistaPerfilResponse perfil(@PathVariable Long id) { return service.perfil(id); }
}
