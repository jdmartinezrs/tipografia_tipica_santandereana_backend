package com.miproyecto.backend.compra.repository;

import com.miproyecto.backend.compra.model.CompraEvento;
import org.springframework.data.repository.Repository;

/** RF-17 RN-4 · Solo permite agregar y consultar. */
public interface CompraEventoRepository extends Repository<CompraEvento, Long> {
    CompraEvento save(CompraEvento evento);
    boolean existsByTransaccionIdAndEstadoPasarela(String transaccionId, String estadoPasarela);
}
