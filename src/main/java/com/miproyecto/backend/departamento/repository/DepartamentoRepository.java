package com.miproyecto.backend.departamento.repository;

import com.miproyecto.backend.departamento.model.Departamento;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartamentoRepository extends JpaRepository<Departamento, Long> {
    Optional<Departamento> findByPaisPaisIdAndCodigoIgnoreCase(Long paisId, String codigo);
    Optional<Departamento> findFirstByPaisPaisIdAndNombreIgnoreCase(Long paisId, String nombre);
}
