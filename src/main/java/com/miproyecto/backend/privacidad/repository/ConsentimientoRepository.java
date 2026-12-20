package com.miproyecto.backend.privacidad.repository;

import com.miproyecto.backend.privacidad.model.Consentimiento;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentimientoRepository extends JpaRepository<Consentimiento, Long> {
    /** El estado actual de una autorización es su fila más reciente. */
    Optional<Consentimiento> findFirstByUsuarioUsuarioIdAndTipoOrderByFechaDescConsentimientoIdDesc(Long usuarioId, Consentimiento.Tipo tipo);
    List<Consentimiento> findByUsuarioUsuarioIdOrderByFechaDescConsentimientoIdDesc(Long usuarioId);
}
