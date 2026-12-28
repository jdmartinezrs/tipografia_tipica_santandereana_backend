package com.miproyecto.backend.cupon.repository;

import com.miproyecto.backend.cupon.model.Cupon;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CuponRepository extends JpaRepository<Cupon, Long> {
    boolean existsByCodigo(String codigo);
    Optional<Cupon> findByCodigo(String codigo);
    Page<Cupon> findAllByCodigoContainingOrderByCuponIdDesc(String codigo, Pageable pagina);

    /** RN-7 · Las compras con el mismo cupón se registran de una en una. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cupon c where c.cuponId = :id")
    Optional<Cupon> bloquear(Long id);
}
