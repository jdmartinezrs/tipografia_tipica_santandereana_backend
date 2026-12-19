package com.miproyecto.backend.ciudad.repository;

import com.miproyecto.backend.ciudad.model.Ciudad;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CiudadRepository extends JpaRepository<Ciudad, Long> {
    Optional<Ciudad> findByCodigoExterno(Long codigoExterno);
    Optional<Ciudad> findFirstByDepartamentoDepartamentoIdAndNombreIgnoreCase(Long departamentoId, String nombre);
}
