package com.miproyecto.backend.ubicacion.controller;

import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.*;
import com.miproyecto.backend.ubicacion.service.UbicacionService;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Endpoints públicos de solo lectura (RF-04). */
@RestController
@RequestMapping("/api/ubicaciones")
public class UbicacionController {
    private static final CacheControl UN_DIA = CacheControl.maxAge(Duration.ofDays(1)).cachePublic();
    private final UbicacionService service;
    public UbicacionController(UbicacionService service) { this.service = service; }

    @GetMapping("/paises")
    public ResponseEntity<List<PaisResponse>> paises() { return ok(service.paises()); }

    @GetMapping("/paises/{iso2}/departamentos")
    public ResponseEntity<List<DepartamentoResponse>> departamentos(@PathVariable String iso2) { return ok(service.departamentos(iso2)); }

    @GetMapping("/paises/{iso2}/departamentos/{iso}/ciudades")
    public ResponseEntity<List<CiudadResponse>> ciudades(@PathVariable String iso2, @PathVariable String iso) {
        return ok(service.ciudades(iso2, iso));
    }

    private static <T> ResponseEntity<T> ok(T body) { return ResponseEntity.ok().cacheControl(UN_DIA).body(body); }
}
