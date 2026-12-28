package com.miproyecto.backend.cupon.controller;

import com.miproyecto.backend.cupon.dto.CuponDtos.*;
import com.miproyecto.backend.cupon.service.CuponAdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/cupones")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCuponController {
    private final CuponAdminService service;

    public AdminCuponController(CuponAdminService service) { this.service = service; }

    @GetMapping
    public Pagina listar(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.listar(q, page, size);
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Detalle crear(@Valid @RequestBody Guardar r) { return service.crear(r); }

    @PutMapping("/{id}")
    public Detalle editar(@PathVariable Long id, @Valid @RequestBody Guardar r) { return service.editar(id, r); }

    @PatchMapping("/{id}/estado")
    public Detalle estado(@PathVariable Long id, @Valid @RequestBody Estado r) { return service.cambiarEstado(id, r.activo()); }
}
