package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.tipografia.dto.CatalogoDetalleResponse;
import com.miproyecto.backend.tipografia.dto.CatalogoListadoResponse;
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
    private static final int MAX_PAGE_SIZE = 50;
    private final TipografiaRepository tipografias;
    private final VarianteRepository variantes;

    public CatalogoService(TipografiaRepository tipografias, VarianteRepository variantes) {
        this.tipografias = tipografias;
        this.variantes = variantes;
    }

    public CatalogoListadoResponse listar(String q, int page, int size) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page debe ser mayor o igual a 0");
        int pageSize = Math.min(size, MAX_PAGE_SIZE);
        if (pageSize < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "size debe ser mayor que 0");
        String search = normalize(q);
        var result = tipografias.buscarCatalogo(search,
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

    private String normalize(String q) {
        if (q == null) return null;
        String value = q.trim();
        if (value.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q no puede superar 100 caracteres");
        if (value.isEmpty()) return null;
        return value.toLowerCase(java.util.Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
