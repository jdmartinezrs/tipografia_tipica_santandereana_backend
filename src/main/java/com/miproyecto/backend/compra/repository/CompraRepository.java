package com.miproyecto.backend.compra.repository;

import com.miproyecto.backend.compra.model.Compra;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CompraRepository extends JpaRepository<Compra, Long> {
    Optional<Compra> findByReferenciaPago(String referencia);
    Optional<Compra> findByCompraIdAndUsuario_UsernameIgnoreCase(Long compraId, String username);
    Optional<Compra> findByReferenciaPagoAndUsuario_UsernameIgnoreCase(String referencia, String username);
    List<Compra> findAllByUsuario_UsernameIgnoreCaseAndEstado(String username, Compra.Estado estado);

    /** Sin cargar la compra: primero se bloquea al cliente y después se lee. */
    @Query("select c.usuario.username from Compra c where c.referenciaPago = :referencia")
    Optional<String> usernameDeReferencia(String referencia);
}
