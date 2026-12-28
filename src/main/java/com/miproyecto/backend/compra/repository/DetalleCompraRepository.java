package com.miproyecto.backend.compra.repository;

import com.miproyecto.backend.compra.model.DetalleCompra;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DetalleCompraRepository extends JpaRepository<DetalleCompra, Long> {
    @EntityGraph(attributePaths = {"tipografia", "variante", "variante.peso", "licencia"})
    List<DetalleCompra> findAllByCompra_CompraIdOrderByDetalleIdAsc(Long compraId);

    /** RF-23 RN-1. */
    @Query("select d from DetalleCompra d join fetch d.compra c join fetch d.tipografia t join fetch t.artista join fetch d.licencia "
            + "left join fetch d.pesos v left join fetch v.peso where lower(c.usuario.username) = lower(:username) "
            + "and c.estado = com.miproyecto.backend.compra.model.Compra.Estado.PAGADA order by c.fecha desc, c.compraId desc, d.detalleId")
    List<DetalleCompra> pagados(String username);

    @EntityGraph(attributePaths = {"compra", "tipografia", "pesos", "pesos.peso"})
    Optional<DetalleCompra> findByDetalleIdAndCompra_Usuario_UsernameIgnoreCase(Long detalleId, String username);
}
