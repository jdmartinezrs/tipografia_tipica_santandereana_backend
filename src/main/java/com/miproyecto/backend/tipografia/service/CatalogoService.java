package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.tipografia.dto.CatalogoDetalleResponse;
import com.miproyecto.backend.tipografia.dto.CatalogoFiltrosResponse;
import com.miproyecto.backend.tipografia.dto.CatalogoListadoResponse;
import java.math.BigDecimal;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

    public CatalogoService(TipografiaRepository tipografias, VarianteRepository variantes) {
        this.tipografias = tipografias;
        this.variantes = variantes;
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
                PageRequest.of(page, pageSize, Sort.by(Sort.Direction.ASC, "nombre")));
        List<Long> ids = result.getContent().stream().map(TipografiaRepository.CatalogoListado::getId).toList();
        Map<Long, List<CatalogoListadoResponse.Variante>> variantesPorTipografia = ids.isEmpty() ? Map.of()
                : variantes.findCatalogoListVariants(ids).stream().filter(v -> v.getPreviewUrl() != null).collect(Collectors.groupingBy(
                        VarianteRepository.CatalogoVarianteListado::getTipografiaId,
                        Collectors.mapping(v -> new CatalogoListadoResponse.Variante(v.getId(), v.getPeso(),
                                v.getGrosor(), v.getEstilo().name(), v.getPreviewUrl()), Collectors.toList())));
        var items = result.getContent().stream().map(row -> new CatalogoListadoResponse.Item(row.getId(), row.getNombre(),
                row.getSlug(), row.getArtista(), row.getCategoria(), row.getPrecioDesde(), row.getPreviewUrl(),
                row.getTotalVariantes(), variantesPorTipografia.getOrDefault(row.getId(), List.of()))).toList();
        return new CatalogoListadoResponse(items, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    public CatalogoDetalleResponse detalle(String slug) {
        Tipografia tipografia = tipografias.findBySlugAndEstado(slug, Tipografia.Estado.PUBLICADA)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var detalleVariantes = variantes.findCatalogoDetailByTipografiaId(tipografia.getTipografiaId()).stream()
                .map(v -> new CatalogoDetalleResponse.Variante(v.getVarianteId(), v.getPeso().getNombre(),
                        v.getPeso().getGrosor(), v.getEstilo().name(), v.getPrecio(), v.getPreviewUrl())).toList();
        return new CatalogoDetalleResponse(tipografia.getTipografiaId(), tipografia.getNombre(), tipografia.getSlug(),
                tipografia.getDescripcion(), tipografia.getArtista().getNombre(), tipografia.getCategoria().getNombre(),
                tipografia.getPrecioFamilia(), detalleVariantes);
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
