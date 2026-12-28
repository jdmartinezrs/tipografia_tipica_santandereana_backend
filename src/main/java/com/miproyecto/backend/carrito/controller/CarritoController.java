package com.miproyecto.backend.carrito.controller;

import com.miproyecto.backend.carrito.dto.CarritoItemRequest;
import com.miproyecto.backend.carrito.dto.CarritoLicenciaRequest;
import com.miproyecto.backend.carrito.dto.CarritoResponse;
import com.miproyecto.backend.carrito.service.CarritoService;
import com.miproyecto.backend.cupon.dto.CuponDtos;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** RF-12 a RF-15 · Carrito del cliente autenticado. */
@RestController
@RequestMapping("/api/carrito")
public class CarritoController {
    private final CarritoService service;

    public CarritoController(CarritoService service) { this.service = service; }

    @GetMapping public CarritoResponse ver(Authentication a) { return service.ver(a.getName()); }

    @PostMapping("/items")
    public CarritoResponse agregar(Authentication a, @Valid @RequestBody CarritoItemRequest r) { return service.agregar(a.getName(), r); }

    @PatchMapping("/items/{id}")
    public CarritoResponse cambiarLicencia(Authentication a, @PathVariable Long id, @Valid @RequestBody CarritoLicenciaRequest r) {
        return service.cambiarLicencia(a.getName(), id, r.licenciaId());
    }

    @PostMapping("/cupon")
    public CarritoResponse aplicarCupon(Authentication a, @Valid @RequestBody CuponDtos.Aplicar r) { return service.aplicarCupon(a.getName(), r.codigo()); }

    @DeleteMapping("/cupon")
    public CarritoResponse quitarCupon(Authentication a) { return service.quitarCupon(a.getName()); }

    @DeleteMapping("/items/{id}")
    public CarritoResponse quitar(Authentication a, @PathVariable Long id) { return service.quitar(a.getName(), id); }
}
