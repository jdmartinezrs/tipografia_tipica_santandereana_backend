package com.miproyecto.backend.tipografia.repository;

import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.Variante;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VarianteRepository extends JpaRepository<Variante, Long> {
    List<Variante> findAllByTipografia_TipografiaId(Long tipografiaId);

    @EntityGraph(attributePaths = "peso")
    @Query("select v from Variante v where v.tipografia.tipografiaId = :tipografiaId order by v.peso.grosor asc, v.estilo asc")
    List<Variante> findAdminDetailByTipografiaId(@Param("tipografiaId") Long tipografiaId);

    boolean existsByTipografia_TipografiaIdAndPreviewUrlIsNotNull(Long tipografiaId);

    List<Variante> findAllByTipografia_TipografiaIdAndEstilo(Long tipografiaId, Estilo estilo);

    Optional<Variante> findByTipografia_TipografiaIdAndPeso_PesoIdAndEstilo(
            Long tipografiaId, Long pesoId, Estilo estilo);

    boolean existsByTipografia_TipografiaIdAndPeso_NombreIgnoreCaseAndEstiloAndPreviewUrlIsNotNull(
            Long tipografiaId, String pesoNombre, Estilo estilo);
}
