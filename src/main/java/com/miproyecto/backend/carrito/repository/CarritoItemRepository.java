package com.miproyecto.backend.carrito.repository;

import com.miproyecto.backend.carrito.model.CarritoItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CarritoItemRepository extends JpaRepository<CarritoItem, Long> {
    @EntityGraph(attributePaths = {"tipografia", "variante", "licencia"})
    List<CarritoItem> findAllByUsuario_UsuarioIdOrderByItemIdAsc(Long usuarioId);

    /** RN-1 · Un ítem solo existe para su dueño. */
    Optional<CarritoItem> findByItemIdAndUsuario_UsuarioId(Long itemId, Long usuarioId);
}
