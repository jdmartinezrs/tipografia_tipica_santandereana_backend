package com.miproyecto.backend.tipografia.repository;

import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;
import java.util.Optional;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FontFileRepository extends JpaRepository<FontFile, Long> {
    boolean existsByVariante_Tipografia_TipografiaIdAndEstado(Long tipografiaId, FontFile.Estado estado);
    Optional<FontFile> findByVariante_VarianteIdAndFormato(Long varianteId, FontFile.Formato formato);
    List<FontFile> findAllByVariante_VarianteIdInAndEstado(Collection<Long> varianteIds, FontFile.Estado estado);

    /** RF-23 y RF-24 · En cualquier estado: lo comprado se conserva aunque se retire de la venta. */
    @EntityGraph(attributePaths = "variante")
    List<FontFile> findAllByVariante_Tipografia_TipografiaIdIn(Collection<Long> tipografiaIds);
    List<FontFile> findAllByVariante_VarianteIdIn(Collection<Long> varianteIds);

    boolean existsByVariante_Tipografia_TipografiaIdAndVariante_Peso_NombreIgnoreCaseAndVariante_EstiloAndFormato(
            Long tipografiaId, String peso, Estilo estilo, FontFile.Formato formato);
}
