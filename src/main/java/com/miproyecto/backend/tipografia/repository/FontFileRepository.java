package com.miproyecto.backend.tipografia.repository;

import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FontFileRepository extends JpaRepository<FontFile, Long> {
    boolean existsByVariante_Tipografia_TipografiaIdAndEstado(Long tipografiaId, FontFile.Estado estado);
    Optional<FontFile> findByVariante_VarianteIdAndFormato(Long varianteId, FontFile.Formato formato);

    boolean existsByVariante_Tipografia_TipografiaIdAndVariante_Peso_NombreIgnoreCaseAndVariante_EstiloAndFormato(
            Long tipografiaId, String peso, Estilo estilo, FontFile.Formato formato);
}
