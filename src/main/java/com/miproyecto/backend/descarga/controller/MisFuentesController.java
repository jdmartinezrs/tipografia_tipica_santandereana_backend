package com.miproyecto.backend.descarga.controller;

import com.miproyecto.backend.descarga.dto.MisFuentesResponse;
import com.miproyecto.backend.descarga.service.BibliotecaService;
import com.miproyecto.backend.descarga.service.DescargaService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** RF-23 y RF-24. */
@RestController
@RequestMapping("/api/mis-fuentes")
public class MisFuentesController {
    private final BibliotecaService biblioteca;
    private final DescargaService descargas;

    public MisFuentesController(BibliotecaService biblioteca, DescargaService descargas) { this.biblioteca = biblioteca; this.descargas = descargas; }

    @GetMapping
    public List<MisFuentesResponse> ver(Authentication a) { return biblioteca.ver(a.getName()); }

    @GetMapping("/{detalleId}/descarga")
    public void descargar(Authentication a, @PathVariable Long detalleId, @RequestParam(required = false) Long archivo, HttpServletResponse respuesta) throws IOException {
        DescargaService.Entrega entrega = descargas.preparar(a.getName(), detalleId, archivo);
        try {
            respuesta.setContentType(entrega.tipo());
            respuesta.setContentLengthLong(Files.size(entrega.archivo()));
            respuesta.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(entrega.nombre()).build().toString());
            Files.copy(entrega.archivo(), respuesta.getOutputStream());
        } finally {
            DescargaService.borrar(entrega.archivo());
        }
    }
}
