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
@RequestMapping("/api/catalogo")
public class CatalogoController {
    private final CatalogoService catalogoService;

    public CatalogoController(CatalogoService catalogoService) {
        this.catalogoService = catalogoService;
    }

    /** RF-07 · Listado paginado (máximo 12) con búsqueda y filtros combinables. */
    @GetMapping("/tipografias")
    public CatalogoListadoResponse listar(@RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoriaId, @RequestParam(required = false) Long artistaId,
            @RequestParam(required = false) java.math.BigDecimal precioMin, @RequestParam(required = false) java.math.BigDecimal precioMax,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return catalogoService.listar(new CatalogoService.Filtros(q, categoriaId, artistaId, precioMin, precioMax), page, size);
    }

    @GetMapping("/filtros")
    public com.miproyecto.backend.tipografia.dto.CatalogoFiltrosResponse filtros() { return catalogoService.filtros(); }

    @GetMapping("/tipografias/{slug}")
    public CatalogoDetalleResponse detalle(@PathVariable String slug) {
        return catalogoService.detalle(slug);
    }
}
