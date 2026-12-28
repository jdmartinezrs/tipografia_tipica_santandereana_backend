package com.miproyecto.backend.carrito.service;

import com.miproyecto.backend.carrito.dto.CarritoItemRequest;
import com.miproyecto.backend.carrito.dto.CarritoResponse;
import com.miproyecto.backend.carrito.dto.CarritoResponse.*;
import com.miproyecto.backend.carrito.model.CarritoItem;
import com.miproyecto.backend.carrito.repository.CarritoItemRepository;
import com.miproyecto.backend.cupon.service.CuponService;
import com.miproyecto.backend.licencia.repository.LicenciaRepository;
import com.miproyecto.backend.tipografia.dto.CatalogoDetalleResponse;
import com.miproyecto.backend.tipografia.dto.CatalogoDetalleResponse.LicenciaOpcion;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import com.miproyecto.backend.tipografia.service.CatalogoService;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** RF-12 a RF-15 · Reglas del carrito. Los precios salen siempre de la oferta vigente del catálogo (RF-09). */
@Service
@Transactional
public class CarritoService {
    static final String NO_DISPONIBLE = "Este producto ya no está disponible. Quítalo del carrito para continuar.";
    static final String LICENCIA_INACTIVA = "La licencia elegida ya no está disponible. Elige otra.";
    private final CarritoItemRepository items;
    private final UsuarioRepository usuarios;
    private final TipografiaRepository tipografias;
    private final VarianteRepository variantes;
    private final LicenciaRepository licencias;
    private final CatalogoService catalogo;
    private final CuponService cupones;

    public CarritoService(CarritoItemRepository items, UsuarioRepository usuarios, TipografiaRepository tipografias,
            VarianteRepository variantes, LicenciaRepository licencias, CatalogoService catalogo, CuponService cupones) {
        this.items = items; this.usuarios = usuarios; this.tipografias = tipografias;
        this.variantes = variantes; this.licencias = licencias; this.catalogo = catalogo; this.cupones = cupones;
    }

    @Transactional(readOnly = true)
    public CarritoResponse ver(String username) {
        return calcular(usuarios.findByUsernameIgnoreCase(username).orElseThrow(CarritoService::sinUsuario).getUsuarioId());
    }

    public CarritoResponse agregar(String username, CarritoItemRequest r) {
        List<Long> pesos = r.varianteIds() == null ? List.of() : r.varianteIds().stream().distinct().toList();
        if (r.familia() != pesos.isEmpty()) throw error(HttpStatus.BAD_REQUEST, "Elige la familia completa o al menos un peso");
        Usuario usuario = bloquear(username);
        CatalogoDetalleResponse oferta = catalogo.ofertaVigente(r.tipografiaId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "No encontramos esta fuente"));
        exigirLicencia(oferta.licencias(), r.licenciaId());
        List<CarritoItem> deLaFuente = items.findAllByUsuario_UsuarioIdOrderByItemIdAsc(usuario.getUsuarioId()).stream()
                .filter(i -> i.getTipografia().getTipografiaId().equals(r.tipografiaId())).toList();
        Optional<CarritoItem> familia = deLaFuente.stream().filter(CarritoItem::esFamilia).findFirst();

        if (r.familia()) {
            if (oferta.familia() == null) throw error(HttpStatus.BAD_REQUEST, "Esta fuente no se vende como familia completa");
            items.deleteAll(deLaFuente.stream().filter(i -> !i.esFamilia()).toList());                 // RN-5
            guardar(familia, usuario, r, null);
        } else {
            if (familia.isPresent()) throw error(HttpStatus.CONFLICT, "Ya tienes la familia completa de esta fuente en el carrito");
            Set<Long> enVenta = oferta.variantes().stream().map(CatalogoDetalleResponse.Variante::id).collect(Collectors.toSet());
            if (!enVenta.containsAll(pesos)) throw error(HttpStatus.BAD_REQUEST, "Uno de los pesos ya no está disponible");
            for (Long id : pesos)
                guardar(deLaFuente.stream().filter(i -> i.getVariante().getVarianteId().equals(id)).findFirst(), usuario, r, id);
            items.flush();
            completarFamilia(usuario, oferta, enVenta);
        }
        items.flush();
        return calcular(usuario.getUsuarioId());
    }

    public CarritoResponse cambiarLicencia(String username, Long itemId, Long licenciaId) {
        Usuario usuario = bloquear(username);
        CarritoItem item = propio(itemId, usuario);
        exigirLicencia(catalogo.licenciasActivas(), licenciaId);
        item.setLicencia(licencias.getReferenceById(licenciaId));
        items.flush();
        return calcular(usuario.getUsuarioId());
    }

    public CarritoResponse quitar(String username, Long itemId) {
        Usuario usuario = bloquear(username);
        items.delete(propio(itemId, usuario));
        items.flush();
        return calcular(usuario.getUsuarioId());
    }

    /** RF-19 · Un cupón no válido no cambia el que estaba puesto. */
    public CarritoResponse aplicarCupon(String username, String codigo) {
        Long usuarioId = bloquear(username).getUsuarioId();
        cupones.aplicar(usuarioId, codigo, calcular(usuarioId).items().stream().filter(i -> i.aviso() == null).toList());
        return calcular(usuarioId);
    }

    public CarritoResponse quitarCupon(String username) {
        Long usuarioId = bloquear(username).getUsuarioId();
        cupones.quitar(usuarioId);
        return calcular(usuarioId);
    }

    /** RN-12 · Con todos los pesos en el carrito se lleva la familia, salvo que esta cueste más que los pesos por separado. */
    private void completarFamilia(Usuario usuario, CatalogoDetalleResponse oferta, Set<Long> enVenta) {
        if (oferta.familia() == null || oferta.familia().precio().compareTo(oferta.familia().sumaPesos()) > 0) return;
        List<CarritoItem> pesos = items.findAllByUsuario_UsuarioIdOrderByItemIdAsc(usuario.getUsuarioId()).stream()
                .filter(i -> i.getTipografia().getTipografiaId().equals(oferta.id())).toList();
        if (!pesos.stream().map(i -> i.getVariante().getVarianteId()).collect(Collectors.toSet()).containsAll(enVenta)) return;
        Set<Long> usadas = pesos.stream().map(i -> i.getLicencia().getLicenciaId()).collect(Collectors.toSet());
        Long licenciaId = oferta.licencias().stream().filter(l -> usadas.contains(l.id()))
                .max(Comparator.comparing(LicenciaOpcion::precioExtra)).orElseThrow().id();
        items.deleteAll(pesos);
        items.save(new CarritoItem(usuario, tipografias.getReferenceById(oferta.id()), null, licencias.getReferenceById(licenciaId)));
    }

    /** RN-3 · Lo que ya está en el carrito solo cambia de licencia. */
    private void guardar(Optional<CarritoItem> actual, Usuario usuario, CarritoItemRequest r, Long varianteId) {
        var licencia = licencias.getReferenceById(r.licenciaId());
        if (actual.isPresent()) actual.get().setLicencia(licencia);
        else items.save(new CarritoItem(usuario, tipografias.getReferenceById(r.tipografiaId()),
                varianteId == null ? null : variantes.getReferenceById(varianteId), licencia));
    }

    // --- RF-15 · Cálculo ---

    private CarritoResponse calcular(Long usuarioId) {
        List<CarritoItem> guardados = items.findAllByUsuario_UsuarioIdOrderByItemIdAsc(usuarioId);
        List<LicenciaOpcion> activas = catalogo.licenciasActivas();
        Map<Long, LicenciaOpcion> licenciaPorId = activas.stream().collect(Collectors.toMap(LicenciaOpcion::id, Function.identity()));
        Map<Long, Optional<CatalogoDetalleResponse>> ofertas = new HashMap<>();
        List<Item> lineas = guardados.stream().map(i -> linea(i,
                ofertas.computeIfAbsent(i.getTipografia().getTipografiaId(), catalogo::ofertaVigente), licenciaPorId)).toList();
        List<Item> comprables = lineas.stream().filter(i -> i.aviso() == null).toList();
        BigDecimal productos = sumar(comprables, Item::precioBase), extras = sumar(comprables, Item::precioLicencia);
        BigDecimal ahorro = sumar(comprables, i -> i.precioAnterior() == null ? BigDecimal.ZERO : i.precioAnterior().subtract(i.precioBase()));
        int fuentes = (int) lineas.stream().map(Item::tipografiaId).distinct().count();
        Optional<CuponService.Resultado> cupon = cupones.delCarrito(usuarioId, comprables);                               // RF-19
        Map<Long, BigDecimal> descuentos = cupon.map(CuponService.Resultado::descuentos).orElse(Map.of());
        List<Item> conCupon = lineas.stream().map(i -> i.conDescuento(descuentos.getOrDefault(i.id(), BigDecimal.ZERO))).toList();
        BigDecimal descuento = sumar(conCupon, Item::descuento);
        return new CarritoResponse(conCupon, sugerencias(comprables, ofertas, licenciaPorId),
                new Resumen(fuentes, productos, extras, ahorro, descuento, productos.add(extras).subtract(descuento)), activas,
                cupon.map(CuponService.Resultado::cupon).orElse(null));
    }

    private static Item linea(CarritoItem i, Optional<CatalogoDetalleResponse> oferta, Map<Long, LicenciaOpcion> licencias) {
        Tipo tipo = i.esFamilia() ? Tipo.FAMILIA : Tipo.PESO;
        var fuente = i.getTipografia();
        Long licenciaId = i.getLicencia().getLicenciaId();
        List<CatalogoDetalleResponse.Variante> pesos = oferta.map(o -> i.esFamilia()
                ? (o.familia() == null ? List.<CatalogoDetalleResponse.Variante>of() : o.variantes())
                : o.variantes().stream().filter(v -> v.id().equals(i.getVariante().getVarianteId())).toList()).orElse(List.of());
        if (pesos.isEmpty())                                                                           // RN-9
            return new Item(i.getItemId(), tipo, fuente.getTipografiaId(), fuente.getNombre(), fuente.getSlug(),
                    fuente.getArtista().getNombre(), List.of(), List.of(), licenciaId, BigDecimal.ZERO, null, 0,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, NO_DISPONIBLE);
        CatalogoDetalleResponse o = oferta.orElseThrow();
        BigDecimal base = i.esFamilia() ? o.familia().precio() : pesos.get(0).precio();
        boolean ahorra = i.esFamilia() && o.familia().ahorro().signum() > 0;
        LicenciaOpcion licencia = licencias.get(licenciaId);
        BigDecimal extra = licencia == null ? BigDecimal.ZERO : licencia.precioExtra();
        return new Item(i.getItemId(), tipo, o.id(), o.nombre(), o.slug(), o.artista(),
                pesos.stream().map(v -> new Peso(v.id(), v.peso(), v.grosor(), v.estilo(), v.previewUrl())).toList(),
                pesos.stream().flatMap(v -> v.formatos().stream()).distinct().toList(), licenciaId, base,
                ahorra ? o.familia().sumaPesos() : null, ahorra ? o.familia().porcentajeAhorro() : 0, extra,
                licencia == null ? BigDecimal.ZERO : base.add(extra), BigDecimal.ZERO, licencia == null ? LICENCIA_INACTIVA : null);
    }

    /** RN-6 y RN-7. */
    private static List<Sugerencia> sugerencias(List<Item> comprables, Map<Long, Optional<CatalogoDetalleResponse>> ofertas,
            Map<Long, LicenciaOpcion> licencias) {
        Map<Long, List<Item>> pesosPorFuente = comprables.stream().filter(i -> i.tipo() == Tipo.PESO)
                .collect(Collectors.groupingBy(Item::tipografiaId, LinkedHashMap::new, Collectors.toList()));
        List<Sugerencia> resultado = new ArrayList<>();
        pesosPorFuente.forEach((id, pesos) -> {
            CatalogoDetalleResponse o = ofertas.get(id).orElseThrow();
            if (o.familia() == null || sumar(pesos, Item::precioBase).compareTo(o.familia().precio()) < 0) return;
            LicenciaOpcion licencia = pesos.stream().map(p -> licencias.get(p.licenciaId()))
                    .max(Comparator.comparing(LicenciaOpcion::precioExtra)).orElseThrow();
            BigDecimal totalPesos = sumar(pesos, Item::subtotal), totalFamilia = o.familia().precio().add(licencia.precioExtra());
            resultado.add(new Sugerencia(id, o.nombre(), pesos.size(), o.variantes().size(), licencia.id(),
                    totalPesos, totalFamilia, totalPesos.subtract(totalFamilia)));
        });
        return resultado;
    }

    private static BigDecimal sumar(List<Item> lineas, Function<Item, BigDecimal> valor) {
        return lineas.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // --- Apoyo ---

    /** RN-11 · Dos pestañas del mismo cliente no pueden dejar a la vez la familia y sus pesos. */
    private Usuario bloquear(String username) { return usuarios.findForUpdateByUsername(username).orElseThrow(CarritoService::sinUsuario); }

    private CarritoItem propio(Long itemId, Usuario usuario) {
        return items.findByItemIdAndUsuario_UsuarioId(itemId, usuario.getUsuarioId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Este producto ya no está en tu carrito"));
    }

    private static void exigirLicencia(List<LicenciaOpcion> disponibles, Long licenciaId) {
        if (disponibles.stream().noneMatch(l -> l.id().equals(licenciaId)))
            throw error(HttpStatus.BAD_REQUEST, "La licencia elegida no está disponible");
    }

    private static ResponseStatusException sinUsuario() { return error(HttpStatus.UNAUTHORIZED, "Autenticación requerida"); }
    private static ResponseStatusException error(HttpStatus status, String mensaje) { return new ResponseStatusException(status, mensaje); }
}
