package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.peso.model.Peso;
import com.miproyecto.backend.peso.repository.PesoRepository;
import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.model.Variante;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class FontUploadPersistenceService {
    private final TipografiaRepository tipografiaRepository;
    private final PesoRepository pesoRepository;
    private final VarianteRepository varianteRepository;
    private final FontFileRepository fontFileRepository;
    private final TransactionTemplate transactionTemplate;

    public FontUploadPersistenceService(TipografiaRepository tipografiaRepository, PesoRepository pesoRepository,
            VarianteRepository varianteRepository, FontFileRepository fontFileRepository,
            PlatformTransactionManager transactionManager) {
        this.tipografiaRepository = tipografiaRepository;
        this.pesoRepository = pesoRepository;
        this.varianteRepository = varianteRepository;
        this.fontFileRepository = fontFileRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** 404 si la fuente no existe. */
    public boolean esGratuita(Long tipografiaId) {
        return tipografiaRepository.findById(tipografiaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tipografía no encontrada"))
                .isGratuita();
    }

    public String slug(Long tipografiaId) {
        return tipografiaRepository.findById(tipografiaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tipografía no encontrada"))
                .getSlug();
    }

    public boolean fileAlreadyExists(Long tipografiaId, String peso, Estilo estilo, FontFile.Formato formato) {
        return fontFileRepository
                .existsByVariante_Tipografia_TipografiaIdAndVariante_Peso_NombreIgnoreCaseAndVariante_EstiloAndFormato(
                        tipografiaId, peso, estilo, formato);
    }

    public boolean previewAlreadyExists(Long tipografiaId, String peso, Estilo estilo) {
        return varianteRepository.existsByTipografia_TipografiaIdAndPeso_NombreIgnoreCaseAndEstiloAndPreviewUrlIsNotNull(
                tipografiaId, peso, estilo);
    }

    public PersistedFile persist(Long tipografiaId, String pesoNombre, Estilo estilo, FontFile.Formato formato,
            String storageKey, String checksum, BigDecimal sizeKb, BigDecimal defaultPrice,
            BigDecimal overridePrice, String previewUrl) {
        return transactionTemplate.execute(status -> {
            Tipografia tipografia = tipografiaRepository.findById(tipografiaId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tipografía no encontrada"));
            Peso peso = pesoRepository.findByNombreIgnoreCase(pesoNombre)
                    .orElseThrow(() -> new IllegalArgumentException("No existe el peso " + pesoNombre + " en la tabla peso"));
            Variante variante = varianteRepository
                    .findByTipografia_TipografiaIdAndPeso_PesoIdAndEstilo(tipografiaId, peso.getPesoId(), estilo)
                    .orElseGet(() -> {
                        Variante nueva = new Variante();
                        nueva.setTipografia(tipografia);
                        nueva.setPeso(peso);
                        nueva.setEstilo(estilo);
                        nueva.setPrecio(defaultPrice);
                        return nueva;
                    });
            if (overridePrice != null) variante.setPrecio(overridePrice);
            if (variante.getPrecio() == null && !tipografia.isGratuita())
                throw new IllegalArgumentException("La fuente dejó de ser gratuita: vuelve a subir el archivo con su precio");
            if (previewUrl != null) variante.setPreviewUrl(previewUrl);
            variante = varianteRepository.save(variante);

            Optional<FontFile> existing = fontFileRepository.findByVariante_VarianteIdAndFormato(
                    variante.getVarianteId(), formato);
            FontFile fontFile = existing.orElseGet(FontFile::new);
            fontFile.setVariante(variante);
            fontFile.setFormato(formato);
            fontFile.setStorageKey(storageKey);
            fontFile.setChecksumSha256(checksum);
            fontFile.setTamanoKb(sizeKb);
            fontFile.setEstado(FontFile.Estado.DISPONIBLE);
            fontFileRepository.save(fontFile);
            return new PersistedFile(existing.isPresent()
                    ? com.miproyecto.backend.tipografia.dto.FontUploadResult.Estado.ACTUALIZADO
                    : com.miproyecto.backend.tipografia.dto.FontUploadResult.Estado.CREADO);
        });
    }

    public record PersistedFile(com.miproyecto.backend.tipografia.dto.FontUploadResult.Estado estado) {}
}
