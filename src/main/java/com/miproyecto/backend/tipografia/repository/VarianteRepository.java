package com.miproyecto.backend.tipografia.repository;

import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.Variante;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VarianteRepository extends JpaRepository<Variante, Long> {
    List<Variante> findAllByTipografia_TipografiaId(Long tipografiaId);

    List<Variante> findAllByTipografia_TipografiaIdAndEstilo(Long tipografiaId, Estilo estilo);
}
