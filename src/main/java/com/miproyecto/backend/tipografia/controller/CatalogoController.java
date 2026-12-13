package com.miproyecto.backend.tipografia.controller;

import com.miproyecto.backend.tipografia.dto.CatalogoDetalleResponse;
import com.miproyecto.backend.tipografia.dto.CatalogoListadoResponse;
import com.miproyecto.backend.tipografia.service.CatalogoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/catalogo/tipografias")
public class CatalogoController {
    private final CatalogoService catalogoService;

    public CatalogoController(CatalogoService catalogoService) {
        this.catalogoService = catalogoService;
    }

    @GetMapping
    public CatalogoListadoResponse listar(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return catalogoService.listar(q, page, size);
    }

    @GetMapping("/{slug}")
    public CatalogoDetalleResponse detalle(@PathVariable String slug) {
        return catalogoService.detalle(slug);
    }
}
