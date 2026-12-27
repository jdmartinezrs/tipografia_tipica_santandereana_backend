package com.miproyecto.backend.compra.repository;

import com.miproyecto.backend.compra.model.DetalleCompra;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DetalleCompraRepository extends JpaRepository<DetalleCompra, Long> {
    @EntityGraph(attributePaths = {"tipografia", "variante", "variante.peso", "licencia"})
    List<DetalleCompra> findAllByCompra_CompraIdOrderByDetalleIdAsc(Long compraId);
}
