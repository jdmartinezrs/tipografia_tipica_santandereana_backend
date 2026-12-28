package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.artista.repository.ArtistaRepository;
import com.miproyecto.backend.categoria.model.Categoria;
import com.miproyecto.backend.categoria.repository.CategoriaRepository;
import com.miproyecto.backend.tipografia.dto.AdminCatalogItemResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminCreateRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminCreateResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaEstadoResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaGratuitaRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaPreciosRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminListadoResponse;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminDetalleResponse;
import com.miproyecto.backend.tipografia.model.FontFile;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class TipografiaAdminService {
    private static final int MAX_PAGE_SIZE = 50;
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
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
        tipografia.setGratuita(request.gratuita());
        tipografia.setPrecioFamilia(request.gratuita() ? null : request.precioFamilia());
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

    /** Fuentes gratuitas RN-5 · Al quitar la marca, ningún peso puede quedar sin precio. */
    public TipografiaAdminDetalleResponse cambiarGratuita(Long id, TipografiaGratuitaRequest request) {
        Tipografia tipografia = tipografiaRepository.findById(id)
                .orElseThrow(() -> notFound("No existe una tipografía con id " + id));
        if (!request.gratuita()) {
            var sinPrecio = varianteRepository.findAllByTipografia_TipografiaId(id).stream().filter(v -> v.getPrecio() == null).toList();
            if (!sinPrecio.isEmpty() && request.precio() == null)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica el precio por peso para dejar de ofrecerla gratis");
            sinPrecio.forEach(v -> v.setPrecio(request.precio()));
            if (request.precioFamilia() != null) tipografia.setPrecioFamilia(request.precioFamilia());
        }
        tipografia.setGratuita(request.gratuita());
        tipografiaRepository.saveAndFlush(tipografia);
        return detalle(id);
    }

    /** Precios de una fuente (docs/specs/precios-fuentes.md) · Todo o nada. */
    public TipografiaAdminDetalleResponse cambiarPrecios(Long id, TipografiaPreciosRequest request) {
        Tipografia tipografia = tipografiaRepository.findById(id)
                .orElseThrow(() -> notFound("No existe una tipografía con id " + id));
        if (tipografia.isGratuita()) throw conflict("Quita la marca de gratuita para cambiar los precios");
        var pesos = varianteRepository.findAllByTipografia_TipografiaId(id).stream().collect(Collectors.toMap(v -> v.getVarianteId(), Function.identity()));
        if (!request.pesos().stream().allMatch(p -> pesos.containsKey(p.id())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uno de los pesos ya no pertenece a esta fuente");
        // RN-7 · Se mira cómo quedarían todos los pesos, no solo los que cambian.
        Map<Long, java.math.BigDecimal> finales = new java.util.HashMap<>();
        pesos.forEach((pesoId, v) -> { if (v.getPrecio() != null) finales.put(pesoId, v.getPrecio()); });
        request.pesos().forEach(p -> finales.put(p.id(), p.precio()));
        if (request.precioFamilia() != null && pesos.size() > 1
                && finales.values().stream().anyMatch(precio -> precio.compareTo(request.precioFamilia()) > 0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La familia completa no puede costar menos que uno de sus pesos");
        request.pesos().forEach(p -> pesos.get(p.id()).setPrecio(p.precio()));
        tipografia.setPrecioFamilia(request.precioFamilia());
        tipografia.setFechaActualizacion(OffsetDateTime.now());
        tipografiaRepository.saveAndFlush(tipografia);
        return detalle(id);
    }

    @Transactional(readOnly = true)
    public TipografiaAdminListadoResponse listar(String q, int page, int size) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page debe ser mayor o igual a 0");
        int boundedSize = Math.min(size, MAX_PAGE_SIZE);
        if (boundedSize < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "size debe ser mayor que 0");
        String normalized = normalizeQuery(q);
        var result = tipografiaRepository.buscarAdmin(normalized, PageRequest.of(page, boundedSize));
        var items = result.getContent().stream().map(row -> new TipografiaAdminListadoResponse.Item(row.getId(), row.getNombre(),
                row.getSlug(), row.getArtista(), row.getCategoria(), row.getEstado(), row.getTotalVariantes())).toList();
        return new TipografiaAdminListadoResponse(items, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public TipografiaAdminDetalleResponse detalle(Long id) {
        Tipografia tipografia = tipografiaRepository.findById(id)
                .orElseThrow(() -> notFound("No existe una tipografía con id " + id));
        var variantes = varianteRepository.findAdminDetailByTipografiaId(id);
        Set<Long> varianteIds = variantes.stream().map(v -> v.getVarianteId()).collect(Collectors.toSet());
        Map<Long, List<String>> formatos = varianteIds.isEmpty() ? Map.of() : fontFileRepository
                .findAllByVariante_VarianteIdInAndEstado(varianteIds, FontFile.Estado.DISPONIBLE).stream()
                .collect(Collectors.groupingBy(file -> file.getVariante().getVarianteId(),
                        Collectors.mapping(file -> file.getFormato().name(), Collectors.toList())));
        var detailVariants = variantes.stream().map(v -> new TipografiaAdminDetalleResponse.Variante(v.getVarianteId(),
                v.getPeso().getNombre(), v.getPeso().getGrosor(), v.getEstilo().name(), v.getPrecio(),
                v.getPreviewUrl() != null, formatos.getOrDefault(v.getVarianteId(), List.of())))
                .toList();
        return new TipografiaAdminDetalleResponse(tipografia.getTipografiaId(), tipografia.getNombre(), tipografia.getSlug(),
                tipografia.getDescripcion(), tipografia.getArtista().getNombre(), tipografia.getCategoria().getNombre(),
                tipografia.getPrecioFamilia(), tipografia.isGratuita(), tipografia.getEstado(), detailVariants);
    }

    private String normalizeQuery(String q) {
        if (q == null) return null;
        String value = q.trim();
        if (value.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q no puede superar 100 caracteres");
        if (value.isEmpty()) return null;
        String withoutAccents = DIACRITICS.matcher(java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)).replaceAll("");
        return withoutAccents.toLowerCase(java.util.Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
