package com.miproyecto.backend.artista.controller;

import com.miproyecto.backend.artista.dto.ArtistaAdminListadoResponse;
import com.miproyecto.backend.artista.dto.ArtistaAdminRequest;
import com.miproyecto.backend.artista.dto.ArtistaEstadoRequest;
import com.miproyecto.backend.artista.dto.ArtistaResponse;
import com.miproyecto.backend.artista.service.ArtistaAdminService;
import jakarta.validation.Valid;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** RF-10 · Gestión de artistas. {@code GET /api/admin/artistas} (opciones del formulario de fuentes) está en AdminCatalogController. */
@RestController
@RequestMapping("/api/admin/artistas")
@PreAuthorize("hasRole('ADMIN')")
public class AdminArtistaController {
    private final ArtistaAdminService service;

    public AdminArtistaController(ArtistaAdminService service) { this.service = service; }

    @GetMapping("/listado")
    public ArtistaAdminListadoResponse listar(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.listar(q, page, size);
    }

    @GetMapping("/{id}")
    public ArtistaResponse obtener(@PathVariable Long id) { return service.obtener(id); }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ArtistaResponse crear(@Valid @ModelAttribute ArtistaAdminRequest request,
            @RequestParam(value = "foto", required = false) MultipartFile foto) throws IOException {
        return service.crear(request, foto == null ? null : foto.getBytes());
    }

    @PutMapping(path = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ArtistaResponse actualizar(@PathVariable Long id, @Valid @ModelAttribute ArtistaAdminRequest request,
            @RequestParam(value = "foto", required = false) MultipartFile foto) throws IOException {
        return service.actualizar(id, request, foto == null ? null : foto.getBytes());
    }

    @PatchMapping("/{id}/estado")
    public ArtistaResponse cambiarEstado(@PathVariable Long id, @Valid @RequestBody ArtistaEstadoRequest request) {
        return service.cambiarEstado(id, request.estado());
    }
}
