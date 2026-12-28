package com.miproyecto.backend.compra.repository;

import com.miproyecto.backend.compra.model.Compra;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CompraRepository extends JpaRepository<Compra, Long> {
    Optional<Compra> findByReferenciaPago(String referencia);
    Optional<Compra> findByCompraIdAndUsuario_UsernameIgnoreCase(Long compraId, String username);
    Optional<Compra> findByReferenciaPagoAndUsuario_UsernameIgnoreCase(String referencia, String username);
    List<Compra> findAllByUsuario_UsernameIgnoreCaseAndEstado(String username, Compra.Estado estado);

    /** RF-17 RN-7 · Pendientes, y las recientes sin pagar por si se pagaron después. */
    @Query("select c from Compra c where c.referenciaPago is not null and c.total > 0 and c.fecha < :hasta "
            + "and (c.estado = com.miproyecto.backend.compra.model.Compra.Estado.PENDIENTE "
            + "or (c.estado <> com.miproyecto.backend.compra.model.Compra.Estado.PAGADA and c.fecha > :desde)) order by c.fecha")
    List<Compra> porRevisar(OffsetDateTime desde, OffsetDateTime hasta, Limit limite);

    /** RF-19 RN-6 · Pagadas, más las pendientes de otros clientes: la propia se reemplaza al iniciar otra compra. */
    @Query("select count(c) from Compra c where c.cuponId = :cuponId and (c.estado = com.miproyecto.backend.compra.model.Compra.Estado.PAGADA "
            + "or (c.estado = com.miproyecto.backend.compra.model.Compra.Estado.PENDIENTE and c.usuario.usuarioId <> :usuarioId))")
    long usosDelCupon(Long cuponId, Long usuarioId);

    long countByCuponIdAndUsuario_UsuarioIdAndEstado(Long cuponId, Long usuarioId, Compra.Estado estado);

    /** Filas [cuponId, cantidad]. */
    @Query("select c.cuponId, count(c) from Compra c where c.cuponId in :ids "
            + "and c.estado = com.miproyecto.backend.compra.model.Compra.Estado.PAGADA group by c.cuponId")
    List<Object[]> usosPagados(List<Long> ids);

    /** Sin cargar la compra: primero se bloquea al cliente y después se lee. */
    @Query("select c.usuario.username from Compra c where c.referenciaPago = :referencia")
    Optional<String> usernameDeReferencia(String referencia);
}
