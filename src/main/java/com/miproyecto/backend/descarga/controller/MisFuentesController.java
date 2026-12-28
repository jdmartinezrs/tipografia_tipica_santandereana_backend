package com.miproyecto.backend.descarga.controller;

import com.miproyecto.backend.descarga.dto.MisFuentesResponse;
import com.miproyecto.backend.descarga.service.BibliotecaService;
import com.miproyecto.backend.descarga.service.DescargaService;
import jakarta.servlet.http.HttpServletRequest;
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

/** RF-23 a RF-25. */
@RestController
@RequestMapping("/api/mis-fuentes")
public class MisFuentesController {
    private final BibliotecaService biblioteca;
    private final DescargaService descargas;

    public MisFuentesController(BibliotecaService biblioteca, DescargaService descargas) { this.biblioteca = biblioteca; this.descargas = descargas; }

    @GetMapping
    public List<MisFuentesResponse> ver(Authentication a) { return biblioteca.ver(a.getName()); }

    /** La IP es la de la conexión, no una cabecera que el cliente pueda inventar. Detrás de un proxy, configurar server.forward-headers-strategy. */
    @GetMapping("/{detalleId}/descarga")
    public void descargar(Authentication a, @PathVariable Long detalleId, @RequestParam(required = false) Long archivo,
            HttpServletRequest peticion, HttpServletResponse respuesta) throws IOException {
        DescargaService.Entrega entrega = descargas.preparar(a.getName(), detalleId, archivo, peticion.getRemoteAddr());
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
