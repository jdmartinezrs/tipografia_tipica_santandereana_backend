package com.miproyecto.backend.compra.controller;

import com.miproyecto.backend.compra.dto.CompraRequests;
import com.miproyecto.backend.compra.dto.CompraResponse;
import com.miproyecto.backend.compra.service.CompraService;
import com.miproyecto.backend.compra.service.PagoService;
import com.miproyecto.backend.compra.wompi.WompiClient;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

/** RF-16 · Pago del carrito y webhook de la pasarela. */
@RestController
public class CompraController {
    private final PagoService pagos;
    private final CompraService compras;
    private final String resultado;

    public CompraController(PagoService pagos, CompraService compras, @Value("${app.frontend.url}") String frontend) {
        this.pagos = pagos; this.compras = compras; this.resultado = WompiClient.resultado(frontend);
    }

    @PostMapping("/api/compras") @ResponseStatus(HttpStatus.CREATED)
    public CompraResponse iniciar(Authentication a, @Valid @RequestBody CompraRequests.Iniciar r) { return pagos.iniciar(a.getName(), r.total()); }

    @PostMapping("/api/compras/confirmar")
    public CompraResponse confirmar(Authentication a, @Valid @RequestBody CompraRequests.Confirmar r) { return pagos.confirmar(a.getName(), r.transaccionId()); }

    @GetMapping("/api/compras/{id}")
    public CompraResponse ver(Authentication a, @PathVariable Long id) { return compras.ver(a.getName(), id); }

    /** Solo desarrollo: ver {@link WompiClient#urlRegreso}. El destino es fijo; no se puede usar para redirigir a otro sitio. */
    @GetMapping("/api/pagos/wompi/regreso")
    public ResponseEntity<Void> regreso(@RequestParam(defaultValue = "") String id) {
        String destino = id.matches(CompraRequests.TRANSACCION) ? resultado + "?id=" + id : resultado;
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(destino)).build();
    }

    @PostMapping("/api/pagos/wompi/eventos")
    public void evento(@RequestBody JsonNode evento) { pagos.recibirEvento(evento); }
}
