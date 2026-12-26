package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.categoria.model.Categoria;
import com.miproyecto.backend.licencia.model.Licencia;
import com.miproyecto.backend.licencia.repository.LicenciaRepository;
import com.miproyecto.backend.tipografia.dto.CatalogoDetalleResponse;
import com.miproyecto.backend.tipografia.dto.CatalogoFiltrosResponse;
import com.miproyecto.backend.tipografia.dto.CatalogoListadoResponse;
import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.model.Variante;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class CatalogoService {
    /** RF-07 RN-1 · Máximo de fuentes por página. */
    public static final int MAX_PAGE_SIZE = 12;
    private final TipografiaRepository tipografias;
    private final VarianteRepository variantes;
    private final FontFileRepository archivos;
    private final LicenciaRepository licencias;

    public CatalogoService(TipografiaRepository tipografias, VarianteRepository variantes,
            FontFileRepository archivos, LicenciaRepository licencias) {
        this.tipografias = tipografias;
        this.variantes = variantes;
        this.archivos = archivos;
        this.licencias = licencias;
    }

    /** RF-07 RN-4 · Filtros opcionales y combinables del catálogo. */
    public record Filtros(String q, Long categoriaId, Long artistaId, BigDecimal precioMin, BigDecimal precioMax) {
        public static Filtros soloBusqueda(String q) { return new Filtros(q, null, null, null, null); }
    }

    public CatalogoListadoResponse listar(String q, int page, int size) { return listar(Filtros.soloBusqueda(q), page, size); }

    public CatalogoListadoResponse listar(Filtros f, int page, int size) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page debe ser mayor o igual a 0");
        if (size < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "size debe ser mayor que 0");
        int pageSize = Math.min(size, MAX_PAGE_SIZE);
        validarPrecios(f.precioMin(), f.precioMax());
        String search = normalize(f.q());
        var result = tipografias.buscarCatalogo(search, f.categoriaId(), f.artistaId(), f.precioMin(), f.precioMax(),
                PageRequest.of(page, pageSize));
        List<Long> ids = result.getContent().stream().map(TipografiaRepository.CatalogoListado::getId).toList();
        Map<Long, List<CatalogoListadoResponse.Variante>> variantesPorTipografia = ids.isEmpty() ? Map.of()
                : variantes.findCatalogoListVariants(ids).stream().filter(v -> v.getPreviewUrl() != null).collect(Collectors.groupingBy(
                        VarianteRepository.CatalogoVarianteListado::getTipografiaId,
                        Collectors.mapping(v -> new CatalogoListadoResponse.Variante(v.getId(), v.getPeso(),
                                v.getGrosor(), v.getEstilo().name(), v.getPreviewUrl()), Collectors.toList())));
        var items = result.getContent().stream().map(row -> new CatalogoListadoResponse.Item(row.getId(), row.getNombre(),
                row.getSlug(), row.getArtistaId(), row.getArtista(), row.getCategoria(), row.getPrecioDesde(), row.getPreviewUrl(),
                row.getTotalVariantes(), variantesPorTipografia.getOrDefault(row.getId(), List.of()))).toList();
        return new CatalogoListadoResponse(items, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    /** RF-09 · Ficha de una fuente visible en el catálogo: pesos disponibles, oferta de familia y licencias. */
    public CatalogoDetalleResponse detalle(String slug) {
        return tipografias.findBySlugAndEstado(slug, Tipografia.Estado.PUBLICADA).filter(CatalogoService::visible).map(this::ficha)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No encontramos esta fuente"));
    }

    /** RF-15 · La misma ficha del catálogo, para que el carrito cobre exactamente lo que se muestra. Vacía si no está a la venta. */
    public Optional<CatalogoDetalleResponse> ofertaVigente(Long tipografiaId) {
        return tipografias.findById(tipografiaId).filter(t -> t.getEstado() == Tipografia.Estado.PUBLICADA)
                .filter(CatalogoService::visible).map(this::ficha);
    }

    public List<CatalogoDetalleResponse.LicenciaOpcion> licenciasActivas() {
        return licencias.findAllByEstadoOrderByPrecioExtraAscLicenciaIdAsc(Licencia.Estado.ACTIVA).stream()
                .map(l -> new CatalogoDetalleResponse.LicenciaOpcion(l.getLicenciaId(), l.getTipo().name(),
                        l.getDescripcion(), l.getPrecioExtra())).toList();
    }

    private static boolean visible(Tipografia t) {
        return t.getArtista().getEstado() == Artista.Estado.ACTIVO && t.getCategoria().getEstado() == Categoria.Estado.ACTIVA;
    }

    private CatalogoDetalleResponse ficha(Tipografia tipografia) {
        List<Variante> todas = variantes.findCatalogoDetailByTipografiaId(tipografia.getTipografiaId());
        Map<Long, List<String>> formatos = formatosDisponibles(todas);
        List<CatalogoDetalleResponse.Variante> disponibles = todas.stream()
                .filter(v -> formatos.containsKey(v.getVarianteId()))
                .filter(v -> tipografia.isGratuita() || v.getPrecio() != null)
                .sorted(Comparator.comparing((Variante v) -> v.getPeso().getGrosor())
                        .thenComparing(v -> v.getEstilo() == Estilo.NORMAL ? 0 : 1))
                .map(v -> new CatalogoDetalleResponse.Variante(v.getVarianteId(), v.getPeso().getNombre(),
                        v.getPeso().getGrosor(), v.getEstilo().name(), precio(tipografia, v.getPrecio()), v.getPreviewUrl(),
                        formatos.get(v.getVarianteId()))).toList();
        Artista artista = tipografia.getArtista();
        return new CatalogoDetalleResponse(tipografia.getTipografiaId(), tipografia.getNombre(), tipografia.getSlug(),
                tipografia.getDescripcion(), artista.getNombre(),
                new CatalogoDetalleResponse.ArtistaInfo(artista.getArtistaId(), artista.getNombre(), artista.getPais(),
                        artista.getBiografia(), artista.getFotoUrl()),
                tipografia.getCategoria().getNombre(), precio(tipografia, tipografia.getPrecioFamilia()), disponibles,
                familia(precio(tipografia, tipografia.getPrecioFamilia()), disponibles), licenciasActivas());
    }

    /** Fuentes gratuitas RN-2 · Precio base que se muestra y se cobra. */
    private static BigDecimal precio(Tipografia t, BigDecimal guardado) { return t.isGratuita() ? BigDecimal.ZERO : guardado; }

    /** RF-09 RN-2 · Formatos con archivo disponible, por variante. */
    private Map<Long, List<String>> formatosDisponibles(List<Variante> todas) {
        if (todas.isEmpty()) return Map.of();
        return archivos.findAllByVariante_VarianteIdInAndEstado(todas.stream().map(Variante::getVarianteId).toList(),
                        FontFile.Estado.DISPONIBLE).stream()
                .sorted(Comparator.comparing(FontFile::getFormato))
                .collect(Collectors.groupingBy(f -> f.getVariante().getVarianteId(),
                        Collectors.mapping(f -> f.getFormato().name(), Collectors.toList())));
    }

    /** RF-09 RN-5 y RN-6 · El porcentaje se redondea hacia abajo para no prometer más ahorro del real. */
    private static CatalogoDetalleResponse.Familia familia(BigDecimal precio, List<CatalogoDetalleResponse.Variante> disponibles) {
        if (precio == null || disponibles.size() < 2) return null;
        BigDecimal suma = disponibles.stream().map(CatalogoDetalleResponse.Variante::precio).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal ahorro = suma.subtract(precio).max(BigDecimal.ZERO);
        int porcentaje = ahorro.signum() == 0 ? 0
                : ahorro.multiply(BigDecimal.valueOf(100)).divide(suma, 0, RoundingMode.DOWN).intValue();
        return new CatalogoDetalleResponse.Familia(precio, suma, ahorro, porcentaje);
    }

    /** RF-07 RN-6 · Categorías, artistas y rango de precios de las fuentes publicadas. */
    public CatalogoFiltrosResponse filtros() {
        var rango = tipografias.rangoPrecioDelCatalogo();
        return new CatalogoFiltrosResponse(
                tipografias.categoriasDelCatalogo().stream().map(o -> new CatalogoFiltrosResponse.Opcion(o.getId(), o.getNombre())).toList(),
                tipografias.artistasDelCatalogo().stream().map(o -> new CatalogoFiltrosResponse.Opcion(o.getId(), o.getNombre())).toList(),
                rango == null ? null : rango.getMinimo(), rango == null ? null : rango.getMaximo());
    }

    private static void validarPrecios(BigDecimal min, BigDecimal max) {
        if ((min != null && min.signum() < 0) || (max != null && max.signum() < 0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El precio no puede ser negativo");
        if (min != null && max != null && min.compareTo(max) > 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El precio mínimo no puede ser mayor que el máximo");
    }

    /** RF-07 RN-3 · Minúsculas, sin tildes (igual que translate() en la consulta) y con % y _ escapados. */
    static String normalize(String q) {
        if (q == null) return null;
        String value = q.trim();
        if (value.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q no puede superar 100 caracteres");
        if (value.isEmpty()) return null;
        String sinTildes = java.text.Normalizer.normalize(value.toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinTildes.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
