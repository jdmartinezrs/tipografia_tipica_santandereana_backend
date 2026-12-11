package com.miproyecto.backend.tipografia.controller;

import com.miproyecto.backend.tipografia.dto.FontUploadResult;
import com.miproyecto.backend.tipografia.service.FontUploadService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/tipografias")
public class AdminTipografiaController {
    private final FontUploadService fontUploadService;

    public AdminTipografiaController(FontUploadService fontUploadService) {
        this.fontUploadService = fontUploadService;
    }

    @PostMapping(path = "/{tipografiaId}/variantes", consumes = "multipart/form-data")
    public List<FontUploadResult> subirVariantes(@PathVariable Long tipografiaId,
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam("precio") BigDecimal precio,
            @RequestParam(value = "precios", required = false) String precios) {
        return fontUploadService.upload(tipografiaId, files, precio, precios);
    }
}
