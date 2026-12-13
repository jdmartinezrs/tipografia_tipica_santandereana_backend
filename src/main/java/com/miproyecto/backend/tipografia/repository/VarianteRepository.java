package com.miproyecto.backend.tipografia.repository;

import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.Variante;
import java.util.List;
import java.util.Optional;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VarianteRepository extends JpaRepository<Variante, Long> {
    interface CatalogoVarianteListado {
        Long getTipografiaId();
        Long getId();
        String getPeso();
        Short getGrosor();
        Estilo getEstilo();
        String getPreviewUrl();
    }

    List<Variante> findAllByTipografia_TipografiaId(Long tipografiaId);

    @EntityGraph(attributePaths = "peso")
    @Query("select v from Variante v where v.tipografia.tipografiaId = :tipografiaId order by v.peso.grosor asc, v.estilo asc")
    List<Variante> findAdminDetailByTipografiaId(@Param("tipografiaId") Long tipografiaId);

    @EntityGraph(attributePaths = "peso")
    @Query("select v from Variante v where v.tipografia.tipografiaId = :tipografiaId order by v.peso.grosor asc, v.estilo asc")
    List<Variante> findCatalogoDetailByTipografiaId(@Param("tipografiaId") Long tipografiaId);

    @Query("select t.tipografiaId as tipografiaId, v.varianteId as id, p.nombre as peso, p.grosor as grosor, " +
            "v.estilo as estilo, v.previewUrl as previewUrl from Variante v join v.tipografia t join v.peso p " +
            "where t.tipografiaId in :tipografiaIds and v.previewUrl is not null " +
            "order by t.tipografiaId asc, p.grosor asc, case when v.estilo = com.miproyecto.backend.tipografia.model.Estilo.NORMAL then 0 else 1 end asc")
    List<CatalogoVarianteListado> findCatalogoListVariants(@Param("tipografiaIds") Collection<Long> tipografiaIds);

    boolean existsByTipografia_TipografiaIdAndPreviewUrlIsNotNull(Long tipografiaId);

    List<Variante> findAllByTipografia_TipografiaIdAndEstilo(Long tipografiaId, Estilo estilo);

    Optional<Variante> findByTipografia_TipografiaIdAndPeso_PesoIdAndEstilo(
            Long tipografiaId, Long pesoId, Estilo estilo);

    boolean existsByTipografia_TipografiaIdAndPeso_NombreIgnoreCaseAndEstiloAndPreviewUrlIsNotNull(
            Long tipografiaId, String pesoNombre, Estilo estilo);
}
