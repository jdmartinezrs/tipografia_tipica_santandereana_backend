package com.miproyecto.backend.compra.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** RF-17 RN-7 · Recupera los pagos cuyo aviso no llegó. */
@Component
public class RevisionPagos {
    private final PagoService pagos;
    public RevisionPagos(PagoService pagos) { this.pagos = pagos; }

    @Scheduled(initialDelayString = "60000", fixedDelayString = "${app.wompi.revision-ms:300000}")
    public void revisar() { pagos.revisar(); }
}
