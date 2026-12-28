package com.miproyecto.backend.compra.service;

import com.miproyecto.backend.compra.dto.CompraResponse;
import com.miproyecto.backend.compra.model.Compra;
import com.miproyecto.backend.compra.model.CompraEvento.Origen;
import com.miproyecto.backend.compra.service.CompraService.EnRevision;
import com.miproyecto.backend.compra.wompi.Transaccion;
import com.miproyecto.backend.compra.wompi.WompiClient;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
    private static final List<String> ORDEN = List.of("DECLINED", "ERROR", "VOIDED", "PENDING", "APPROVED");
    private final CompraService compras;
    private final WompiClient wompi;

    public PagoService(CompraService compras, WompiClient wompi) { this.compras = compras; this.wompi = wompi; }

    /** RF-16 RN-11 y RF-17 RN-6 · Antes de reemplazar una compra pendiente comprueba si ya se pagó. */
    public CompraResponse iniciar(String username, BigDecimal totalMostrado) {
        boolean yaPagada = false;
        for (EnRevision c : compras.pendientes(username)) {
            actualizar(c);
            yaPagada |= compras.ver(username, c.id()).estado() == Compra.Estado.PAGADA;
        }
        if (yaPagada) throw new ResponseStatusException(HttpStatus.CONFLICT, "Acabamos de confirmar el pago de tu compra anterior. Revisa tu carrito antes de pagar de nuevo.");
        return compras.crear(username, totalMostrado);
    }

    /** RF-17 RN-7 a RN-9 · Tarea programada: busca pagos de los que no llegó aviso y cancela lo que venció sin pagarse. */
    public void revisar() {
        if (!wompi.configurado()) return;
        for (EnRevision c : compras.porRevisar()) {
            try {
                if (!actualizar(c) && c.vencida()) compras.cancelarSinPago(c.referencia());
            } catch (ResponseStatusException ex) {
                log.warn("Revisión de pagos interrumpida: Wompi no responde");                                         // seguirá en la próxima
                return;
            } catch (RuntimeException ex) {
                log.error("No se pudo revisar la compra {}", c.id(), ex);
            }
        }
    }

    /** Aplica todos los intentos de pago; el aprobado al final, para que decida. Devuelve si hubo alguno. */
    private boolean actualizar(EnRevision c) {
        List<Transaccion> intentos = new ArrayList<>(wompi.buscarPorReferencia(c.referencia()));
        if (c.transaccionId() != null && intentos.stream().noneMatch(t -> c.transaccionId().equals(t.id())))
            wompi.consultar(c.transaccionId()).ifPresent(intentos::add);
        intentos.sort(Comparator.comparingInt(t -> ORDEN.indexOf(String.valueOf(t.status()))));
        intentos.forEach(t -> compras.aplicar(t, Origen.REVISION));
        return !intentos.isEmpty();
    }

    /** RN-7 y RN-13 · Regreso del cliente: actualiza la compra y la devuelve solo si es suya. */
    public CompraResponse confirmar(String username, String transaccionId) {
        Transaccion t = wompi.consultar(transaccionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No encontramos este pago"));
        compras.aplicar(t, Origen.REGRESO);
        return compras.verPorReferencia(username, t.reference());
    }

    /** RN-6 y RN-7 · El evento solo avisa: el resultado se consulta a Wompi. */
    public void recibirEvento(JsonNode evento) {
        if (!wompi.firmaValida(evento)) {
            log.warn("Evento de Wompi con firma inválida");                                                           // sin el contenido
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Firma inválida");
        }
        if (!"transaction.updated".equals(evento.path("event").asString(""))) return;
        wompi.consultar(evento.path("data").path("transaction").path("id").asString(""))
                .ifPresent(t -> compras.aplicar(t, Origen.WEBHOOK));
    }
}
