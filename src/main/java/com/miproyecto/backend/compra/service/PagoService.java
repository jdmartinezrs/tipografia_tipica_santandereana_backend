package com.miproyecto.backend.compra.service;

import com.miproyecto.backend.compra.dto.CompraResponse;
import com.miproyecto.backend.compra.wompi.Transaccion;
import com.miproyecto.backend.compra.wompi.WompiClient;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/** RF-16 · Une a Wompi con las compras. Sin transacción propia: no se consulta por red con filas bloqueadas. */
@Service
public class PagoService {
    private static final Logger log = LoggerFactory.getLogger(PagoService.class);
    private final CompraService compras;
    private final WompiClient wompi;

    public PagoService(CompraService compras, WompiClient wompi) { this.compras = compras; this.wompi = wompi; }

    /** RN-11 · Antes de rechazar por un pago en proceso, comprueba si ya terminó. */
    public CompraResponse iniciar(String username, BigDecimal totalMostrado) {
        for (String id : compras.transaccionesEnProceso(username)) wompi.consultar(id).ifPresent(compras::aplicar);
        return compras.crear(username, totalMostrado);
    }

    /** RN-7 y RN-13 · Regreso del cliente: actualiza la compra y la devuelve solo si es suya. */
    public CompraResponse confirmar(String username, String transaccionId) {
        Transaccion t = wompi.consultar(transaccionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No encontramos este pago"));
        compras.aplicar(t);
        return compras.verPorReferencia(username, t.reference());
    }

    /** RN-6 y RN-7 · El evento solo avisa: el resultado se consulta a Wompi. */
    public void recibirEvento(JsonNode evento) {
        if (!wompi.firmaValida(evento)) {
            log.warn("Evento de Wompi con firma inválida");                                                           // sin el contenido
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Firma inválida");
        }
        if (!"transaction.updated".equals(evento.path("event").asString(""))) return;
        wompi.consultar(evento.path("data").path("transaction").path("id").asString("")).ifPresent(compras::aplicar);
    }
}
