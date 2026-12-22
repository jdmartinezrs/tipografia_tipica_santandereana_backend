package com.miproyecto.backend.licencia.repository;

import com.miproyecto.backend.licencia.model.Licencia;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LicenciaRepository extends JpaRepository<Licencia, Long> {
    List<Licencia> findAllByEstadoOrderByPrecioExtraAscLicenciaIdAsc(Licencia.Estado estado);
}
