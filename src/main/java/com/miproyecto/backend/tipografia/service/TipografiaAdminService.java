package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.artista.repository.ArtistaRepository;
import com.miproyecto.backend.categoria.model.Categoria;
import com.miproyecto.backend.categoria.repository.CategoriaRepository;
import com.miproyecto.backend.tipografia.dto.AdminCatalogItemResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminCreateRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminCreateResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaEstadoResponse;
import com.miproyecto.backend.tipografia.model.FontFile;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class TipografiaAdminService {
    private final ArtistaRepository artistaRepository;
    private final CategoriaRepository categoriaRepository;
    private final TipografiaRepository tipografiaRepository;
    private final VarianteRepository varianteRepository;
    private final FontFileRepository fontFileRepository;
    private final SlugGenerator slugGenerator;

    public TipografiaAdminService(ArtistaRepository artistaRepository, CategoriaRepository categoriaRepository,
            TipografiaRepository tipografiaRepository, VarianteRepository varianteRepository,
            FontFileRepository fontFileRepository, SlugGenerator slugGenerator) {
        this.artistaRepository = artistaRepository;
        this.categoriaRepository = categoriaRepository;
        this.tipografiaRepository = tipografiaRepository;
        this.varianteRepository = varianteRepository;
        this.fontFileRepository = fontFileRepository;
        this.slugGenerator = slugGenerator;
    }

    @Transactional(readOnly = true)
    public List<AdminCatalogItemResponse> artistasActivos() {
        return artistaRepository.findAllByEstadoOrderByNombreAsc(Artista.Estado.ACTIVO).stream()
                .map(artista -> new AdminCatalogItemResponse(artista.getArtistaId(), artista.getNombre())).toList();
    }

    @Transactional(readOnly = true)
    public List<AdminCatalogItemResponse> categoriasActivas() {
        return categoriaRepository.findAllByEstadoOrderByNombreAsc(Categoria.Estado.ACTIVA).stream()
                .map(categoria -> new AdminCatalogItemResponse(categoria.getCategoriaId(), categoria.getNombre())).toList();
    }

    public TipografiaAdminCreateResponse crear(TipografiaAdminCreateRequest request) {
        Artista artista = artistaRepository.findById(request.artistaId())
                .filter(item -> item.getEstado() == Artista.Estado.ACTIVO)
                .orElseThrow(() -> notFound("No existe un artista activo con id " + request.artistaId()));
        Categoria categoria = categoriaRepository.findById(request.categoriaId())
                .filter(item -> item.getEstado() == Categoria.Estado.ACTIVA)
                .orElseThrow(() -> notFound("No existe una categoría activa con id " + request.categoriaId()));

        String slug = slugGenerator.generate(request.nombre());
        if (tipografiaRepository.existsBySlug(slug)) {
            throw conflict("Ya existe una tipografía con el slug " + slug);
        }

        Tipografia tipografia = new Tipografia();
        tipografia.setNombre(request.nombre());
        tipografia.setDescripcion(request.descripcion());
        tipografia.setPrecioFamilia(request.precioFamilia());
        tipografia.setArtista(artista);
        tipografia.setCategoria(categoria);
        tipografia.setSlug(slug);
        tipografia.setEstado(Tipografia.Estado.OCULTA);
        try {
            Tipografia saved = tipografiaRepository.saveAndFlush(tipografia);
            return new TipografiaAdminCreateResponse(saved.getTipografiaId(), saved.getNombre(), saved.getSlug(), saved.getEstado());
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Ya existe una tipografía con el slug " + slug);
        }
    }

    public TipografiaEstadoResponse cambiarEstado(Long id, Tipografia.Estado estado) {
        Tipografia tipografia = tipografiaRepository.findById(id)
                .orElseThrow(() -> notFound("No existe una tipografía con id " + id));
        if (estado == Tipografia.Estado.PUBLICADA) {
            if (!fontFileRepository.existsByVariante_Tipografia_TipografiaIdAndEstado(id, FontFile.Estado.DISPONIBLE)) {
                throw conflict("Sin archivos disponibles");
            }
            if (!varianteRepository.existsByTipografia_TipografiaIdAndPreviewUrlIsNotNull(id)) {
                throw conflict("Sin vista previa: falló la generación del preview");
            }
        }
        tipografia.setEstado(estado);
        tipografia.setFechaActualizacion(OffsetDateTime.now());
        Tipografia saved = tipografiaRepository.save(tipografia);
        return new TipografiaEstadoResponse(saved.getTipografiaId(), saved.getSlug(), saved.getEstado());
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
