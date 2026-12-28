package com.miproyecto.backend.tipografia.controller;

import com.miproyecto.backend.tipografia.dto.FontUploadResult;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminCreateRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminCreateResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaEstadoRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaEstadoResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaGratuitaRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaPreciosRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminListadoResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminDetalleResponse;
import com.miproyecto.backend.tipografia.service.FontUploadService;
import com.miproyecto.backend.tipografia.service.TipografiaAdminService;
import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/tipografias")
@PreAuthorize("hasRole('ADMIN')")
public class AdminTipografiaController {
    private final FontUploadService fontUploadService;
    private final TipografiaAdminService tipografiaAdminService;

    public AdminTipografiaController(FontUploadService fontUploadService, TipografiaAdminService tipografiaAdminService) {
        this.fontUploadService = fontUploadService;
        this.tipografiaAdminService = tipografiaAdminService;
    }

    @GetMapping
    public TipografiaAdminListadoResponse listar(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return tipografiaAdminService.listar(q, page, size);
    }

    @GetMapping("/{id}")
    public TipografiaAdminDetalleResponse detalle(@PathVariable Long id) {
        return tipografiaAdminService.detalle(id);
    }

    @PostMapping
    public ResponseEntity<TipografiaAdminCreateResponse> crear(@Valid @RequestBody TipografiaAdminCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tipografiaAdminService.crear(request));
    }

    @PatchMapping("/{id}/estado")
    public TipografiaEstadoResponse cambiarEstado(@PathVariable Long id, @Valid @RequestBody TipografiaEstadoRequest request) {
        return tipografiaAdminService.cambiarEstado(id, request.estado());
    }

    @PatchMapping("/{id}/gratuita")
    public TipografiaAdminDetalleResponse cambiarGratuita(@PathVariable Long id, @Valid @RequestBody TipografiaGratuitaRequest request) {
        return tipografiaAdminService.cambiarGratuita(id, request);
    }

    @PutMapping("/{id}/precios")
    public TipografiaAdminDetalleResponse cambiarPrecios(@PathVariable Long id, @Valid @RequestBody TipografiaPreciosRequest request) {
        return tipografiaAdminService.cambiarPrecios(id, request);
    }

    @PostMapping(path = "/{tipografiaId}/variantes", consumes = "multipart/form-data")
    public List<FontUploadResult> subirVariantes(@PathVariable Long tipografiaId,
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(value = "precio", required = false) BigDecimal precio,
            @RequestParam(value = "precios", required = false) String precios) {
        return fontUploadService.upload(tipografiaId, files, precio, precios);
    }
}
