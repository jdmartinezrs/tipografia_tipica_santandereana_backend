package com.miproyecto.backend.storage;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Mantiene coherentes los archivos del bucket con la transacción de base de datos. */
public final class LimpiezaTransaccional {
    private LimpiezaTransaccional() {}

    /** Tras confirmar se borra lo que ya no se usa; si la transacción se revierte, se borra lo recién subido. */
    public static void alTerminar(Runnable siConfirma, Runnable siRevierte) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) { siConfirma.run(); return; }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) siConfirma.run(); else siRevierte.run();
            }
        });
    }
}
