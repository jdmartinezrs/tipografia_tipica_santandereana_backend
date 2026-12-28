package com.miproyecto.backend.descarga.service;

import com.miproyecto.backend.compra.model.Compra;
import com.miproyecto.backend.compra.model.DetalleCompra;
import com.miproyecto.backend.compra.repository.DetalleCompraRepository;
import com.miproyecto.backend.descarga.dto.MisFuentesResponse;
import com.miproyecto.backend.descarga.model.Descarga;
import com.miproyecto.backend.descarga.repository.DescargaRepository;
import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.model.Variante;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** RF-23 y RF-24 · Lo comprado y a qué da derecho. No habla con el almacenamiento: de eso se ocupa {@link DescargaService}. */
@Service
public class BibliotecaService {
    /** Archivo que el cliente puede recibir. {@code clave} no sale del servidor. */
    public record Permitido(Long id, String clave, String nombre) {}
    public record Permiso(String slug, List<Permitido> archivos) {}

    private final DetalleCompraRepository detalles;
    private final FontFileRepository archivos;
    private final DescargaRepository descargas;

    public BibliotecaService(DetalleCompraRepository detalles, FontFileRepository archivos, DescargaRepository descargas) {
        this.detalles = detalles; this.archivos = archivos; this.descargas = descargas;
    }

    @Transactional(readOnly = true)
    public List<MisFuentesResponse> ver(String username) {
        List<DetalleCompra> lineas = detalles.pagados(username);                                                      // RN-1
        if (lineas.isEmpty()) return List.of();
        Set<Long> fuentes = lineas.stream().map(d -> d.getTipografia().getTipografiaId()).collect(Collectors.toSet());
        Map<Long, List<FontFile>> porPeso = archivos.findAllByVariante_Tipografia_TipografiaIdIn(fuentes).stream()
                .collect(Collectors.groupingBy(f -> f.getVariante().getVarianteId()));
        Set<Long> comprados = lineas.stream().flatMap(d -> d.getPesos().stream()).map(Variante::getVarianteId).collect(Collectors.toSet());
        Map<Long, Long> nuevos = porPeso.values().stream()
                .filter(l -> l.stream().anyMatch(f -> f.getEstado() == FontFile.Estado.DISPONIBLE))
                .map(l -> l.get(0).getVariante()).filter(v -> !comprados.contains(v.getVarianteId()))
                .collect(Collectors.groupingBy(v -> v.getTipografia().getTipografiaId(), Collectors.counting()));
        Map<Compra, List<DetalleCompra>> porCompra = lineas.stream()
                .collect(Collectors.groupingBy(DetalleCompra::getCompra, LinkedHashMap::new, Collectors.toList()));
        return porCompra.entrySet().stream().map(e -> {
            Compra c = e.getKey();
            return new MisFuentesResponse(c.getCompraId(), c.getReferenciaPago(), c.getFechaPago() != null ? c.getFechaPago() : c.getFecha(),
                    c.getMetodoPago(), c.getTotal(), c.getCuponCodigo(), c.getDescuento(),
                    e.getValue().stream().map(d -> fuente(d, porPeso, nuevos)).toList());
        }).toList();
    }

    private static MisFuentesResponse.Fuente fuente(DetalleCompra d, Map<Long, List<FontFile>> porPeso, Map<Long, Long> nuevos) {
        Tipografia t = d.getTipografia();
        boolean enCatalogo = t.getEstado() == Tipografia.Estado.PUBLICADA;
        return new MisFuentesResponse.Fuente(d.getDetalleId(), t.getNombre(), t.getSlug(), t.getArtista().getNombre(), enCatalogo, d.isEsFamilia(),
                d.getLicencia().getTipo().name(), d.getSubtotal().add(d.getDescuento()),
                d.isEsFamilia() && enCatalogo ? nuevos.getOrDefault(t.getTipografiaId(), 0L).intValue() : 0,                // RN-3
                ordenados(d.getPesos()).map(v -> new MisFuentesResponse.Peso(v.getVarianteId(), v.getPeso().getNombre(), v.getPeso().getGrosor(),
                        v.getEstilo().name(), v.getPreviewUrl(), porPeso.getOrDefault(v.getVarianteId(), List.of()).stream()
                                .sorted(Comparator.comparing(FontFile::getFormato))
                                .map(f -> new MisFuentesResponse.Archivo(f.getFileId(), f.getFormato().name(), nombre(t.getSlug(), v, f))).toList())).toList());
    }

    /** RN-4 y RN-5 · Se comprueba en cada descarga; {@code archivoId} nulo = todo el producto. */
    @Transactional(readOnly = true)
    public Permiso autorizar(String username, Long detalleId, Long archivoId) {
        DetalleCompra d = detalles.findByDetalleIdAndCompra_Usuario_UsernameIgnoreCase(detalleId, username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No encontramos esta compra"));
        if (d.getCompra().getEstado() != Compra.Estado.PAGADA)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes descargar fuentes de una compra pagada");
        String slug = d.getTipografia().getSlug();
        Map<Long, Variante> pesos = d.getPesos().stream().collect(Collectors.toMap(Variante::getVarianteId, v -> v));
        List<Permitido> permitidos = (pesos.isEmpty() ? List.<FontFile>of() : archivos.findAllByVariante_VarianteIdIn(pesos.keySet())).stream()
                .filter(f -> archivoId == null || archivoId.equals(f.getFileId()))
                .map(f -> new Permitido(f.getFileId(), f.getStorageKey(), nombre(slug, pesos.get(f.getVariante().getVarianteId()), f))).toList();
        if (permitidos.isEmpty())
            throw archivoId == null ? new ResponseStatusException(HttpStatus.NOT_FOUND, "Esta compra no tiene archivos disponibles. Escríbenos para ayudarte.")
                    : new ResponseStatusException(HttpStatus.FORBIDDEN, "Este archivo no está incluido en tu compra");
        return new Permiso(slug, permitidos);
    }

    /** RF-25 RN-9 · Una fila por archivo, también en un ZIP. */
    @Transactional
    public void registrar(Long detalleId, Collection<Permitido> entregados, String ip) {
        DetalleCompra d = detalles.findById(detalleId).orElseThrow();
        descargas.saveAll(entregados.stream().map(a -> {
            Descarga registro = new Descarga();
            registro.setUsuario(d.getCompra().getUsuario());
            registro.setDetalleCompra(d);
            registro.setFontFile(archivos.getReferenceById(a.id()));
            registro.setIp(ip);
            return registro;
        }).toList());
    }

    private static java.util.stream.Stream<Variante> ordenados(Collection<Variante> pesos) {
        return pesos.stream().sorted(Comparator.comparing((Variante v) -> v.getPeso().getGrosor()).thenComparing(Variante::getEstilo));
    }

    /** Ejemplo: {@code roboto-slab-Bold-Italica.ttf}. */
    private static String nombre(String slug, Variante v, FontFile f) {
        return (slug + "-" + v.getPeso().getNombre() + (v.getEstilo() == Estilo.ITALICA ? "-Italica" : "")).replaceAll("[^A-Za-z0-9-]", "")
                + "." + f.getFormato().name().toLowerCase(Locale.ROOT);
    }
}
