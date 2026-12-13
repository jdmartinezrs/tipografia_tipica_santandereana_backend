package com.miproyecto.backend.tipografia.controller;

import com.miproyecto.backend.tipografia.dto.AdminCatalogItemResponse;
import com.miproyecto.backend.tipografia.service.TipografiaAdminService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCatalogController {
    private final TipografiaAdminService tipografiaAdminService;

    public AdminCatalogController(TipografiaAdminService tipografiaAdminService) {
        this.tipografiaAdminService = tipografiaAdminService;
    }

    @GetMapping("/artistas")
    public List<AdminCatalogItemResponse> artistasActivos() {
        return tipografiaAdminService.artistasActivos();
    }

    @GetMapping("/categorias")
    public List<AdminCatalogItemResponse> categoriasActivas() {
        return tipografiaAdminService.categoriasActivas();
    }
}
