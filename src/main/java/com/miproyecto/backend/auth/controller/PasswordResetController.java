package com.miproyecto.backend.auth.controller;

import com.miproyecto.backend.auth.dto.OlvidoPasswordRequest;
import com.miproyecto.backend.auth.dto.RestablecerPasswordRequest;
import com.miproyecto.backend.auth.dto.ValidarTokenRequest;
import com.miproyecto.backend.auth.service.PasswordResetService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** RF-03 · Endpoints públicos (cubiertos por /api/auth/** permitAll). */
@RestController
@RequestMapping("/api/auth/password")
public class PasswordResetController {
    private final PasswordResetService service;
    public PasswordResetController(PasswordResetService service) { this.service = service; }

    @PostMapping("/olvido")
    public ResponseEntity<Map<String, String>> olvido(@Valid @RequestBody OlvidoPasswordRequest r) {
        service.solicitar(r.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("mensaje", PasswordResetService.MENSAJE_SOLICITUD));
    }

    @PostMapping("/validar")
    public ResponseEntity<Void> validar(@Valid @RequestBody ValidarTokenRequest r) {
        service.validar(r.token());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/restablecer")
    public ResponseEntity<Void> restablecer(@Valid @RequestBody RestablecerPasswordRequest r) {
        service.restablecer(r.token(), r.passwordNueva());
        return ResponseEntity.noContent().build();
    }
}
