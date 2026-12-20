package com.miproyecto.backend.privacidad.controller;

import com.miproyecto.backend.privacidad.dto.PrivacidadDtos.*;
import com.miproyecto.backend.privacidad.service.PoliticaTratamiento;
import com.miproyecto.backend.privacidad.service.PrivacidadService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** RNF-01 · Política de tratamiento de datos y derechos del titular. */
@RestController
@RequestMapping("/api")
public class PrivacidadController {
    private final PrivacidadService service;
    private final PoliticaTratamiento politica;

    public PrivacidadController(PrivacidadService service, PoliticaTratamiento politica) {
        this.service = service; this.politica = politica;
    }

    public static Origen origen(HttpServletRequest request) {
        return new Origen(request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }

    @GetMapping("/privacidad/politica") public PoliticaResponse politica() { return politica.respuesta(); }

    @GetMapping("/usuarios/me/privacidad") public PrivacidadResponse estado(Authentication a) { return service.estado(a.getName()); }

    @PostMapping("/usuarios/me/consentimiento")
    public PrivacidadResponse aceptar(Authentication a, @Valid @RequestBody AceptarPoliticaRequest r, HttpServletRequest request) {
        return service.aceptar(a.getName(), r, origen(request));
    }

    @PutMapping("/usuarios/me/marketing")
    public PrivacidadResponse marketing(Authentication a, @Valid @RequestBody MarketingRequest r, HttpServletRequest request) {
        return service.marketing(a.getName(), r.acepta(), origen(request));
    }

    @GetMapping("/usuarios/me/datos")
    public ResponseEntity<Map<String, Object>> exportar(Authentication a) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mis-datos.json\"")
                .body(service.exportar(a.getName()));
    }

    @DeleteMapping("/usuarios/me")
    public ResponseEntity<Void> eliminarCuenta(Authentication a, @Valid @RequestBody EliminarCuentaRequest r, HttpServletRequest request) {
        service.eliminarCuenta(a.getName(), r.password(), origen(request));
        return ResponseEntity.noContent().build();
    }
}
