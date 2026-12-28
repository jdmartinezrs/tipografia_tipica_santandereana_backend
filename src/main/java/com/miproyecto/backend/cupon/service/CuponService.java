package com.miproyecto.backend.cupon.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.miproyecto.backend.carrito.dto.CarritoResponse.CuponAplicado;
import com.miproyecto.backend.carrito.dto.CarritoResponse.Item;
import com.miproyecto.backend.compra.model.Compra.Estado;
import com.miproyecto.backend.compra.repository.CompraRepository;
import com.miproyecto.backend.cupon.model.CarritoCupon;
import com.miproyecto.backend.cupon.model.Cupon;
import com.miproyecto.backend.cupon.repository.CarritoCuponRepository;
import com.miproyecto.backend.cupon.repository.CuponRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** RF-19 · Validación y cálculo de cupones. Quien modifica el carrito ya tiene bloqueada la fila del cliente. */
@Service
@Transactional
public class CuponService {
    public static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");
    static final int MAX_FALLOS = 10;
    private final CuponRepository cupones;
    private final CarritoCuponRepository puestos;
    private final CompraRepository compras;
    /** RN-9 · En memoria, por instancia, como los intentos de inicio de sesión. */
    private final Cache<Long, AtomicInteger> fallos = Caffeine.newBuilder().maximumSize(100_000).expireAfterWrite(Duration.ofMinutes(15)).build();

    public CuponService(CuponRepository cupones, CarritoCuponRepository puestos, CompraRepository compras) {
        this.cupones = cupones; this.puestos = puestos; this.compras = compras;
    }

    /** Descuento de cada ítem por su id; vacío si el cupón no se puede usar (y entonces trae aviso). */
    public record Resultado(CuponAplicado cupon, Map<Long, BigDecimal> descuentos) {}

    /** RN-5 · El cupón del carrito, validado de nuevo. */
    @Transactional(readOnly = true)
    public Optional<Resultado> delCarrito(Long usuarioId, List<Item> comprables) {
        return puestos.findById(usuarioId).flatMap(p -> cupones.findById(p.getCuponId())).map(c -> {
            String problema = c.isActivo() ? problema(c, usuarioId, comprables) : "Este cupón ya no está disponible.";
            return new Resultado(new CuponAplicado(c.getCuponId(), c.getCodigo(), descripcion(c, comprables), problema),
                    problema == null ? repartir(c, comprables) : Map.of());
        });
    }

    /** RN-3, RN-4 y RN-9. */
    public void aplicar(Long usuarioId, String codigo, List<Item> comprables) {
        AtomicInteger previos = fallos.getIfPresent(usuarioId);
        if (previos != null && previos.get() >= MAX_FALLOS)
            throw error(HttpStatus.TOO_MANY_REQUESTS, "Probaste demasiados códigos. Inténtalo más tarde.");
        Cupon cupon = cupones.findByCodigo(normalizar(codigo)).filter(Cupon::isActivo).orElseThrow(() -> {
            fallos.get(usuarioId, k -> new AtomicInteger()).incrementAndGet();
            return error(HttpStatus.NOT_FOUND, "Este código no es válido.");
        });
        String problema = problema(cupon, usuarioId, comprables);
        if (problema != null) throw error(HttpStatus.CONFLICT, problema);
        puestos.save(new CarritoCupon(usuarioId, cupon.getCuponId()));
        puestos.flush();
    }

    public void quitar(Long usuarioId) { puestos.findById(usuarioId).ifPresent(puestos::delete); puestos.flush(); }

    /** RN-7 · Antes de calcular la compra, para que el conteo de usos no cambie mientras se registra. */
    public void bloquear(Long usuarioId) { puestos.findById(usuarioId).ifPresent(p -> cupones.bloquear(p.getCuponId())); }

    /** RN-10 · Tras pagar, sale del carrito; si el cliente ya puso otro, ese se queda. */
    public void usado(Long usuarioId, Long cuponId) {
        if (cuponId != null) puestos.findById(usuarioId).filter(p -> p.getCuponId().equals(cuponId)).ifPresent(puestos::delete);
    }

    public static String normalizar(String codigo) { return codigo.trim().toUpperCase(Locale.ROOT); }

    // --- Reglas ---

    private String problema(Cupon c, Long usuarioId, List<Item> comprables) {
        LocalDate hoy = LocalDate.now(COLOMBIA);
        if (hoy.isBefore(c.getInicio())) return "Este cupón aún no está vigente.";
        if (c.getFin() != null && hoy.isAfter(c.getFin())) return "Este cupón ya venció.";
        if (c.getLimitePorCliente() != null
                && compras.countByCuponIdAndUsuario_UsuarioIdAndEstado(c.getCuponId(), usuarioId, Estado.PAGADA) >= c.getLimitePorCliente())
            return "Ya usaste este cupón.";
        if (c.getLimiteTotal() != null && compras.usosDelCupon(c.getCuponId(), usuarioId) >= c.getLimiteTotal())
            return "Este cupón ya alcanzó su límite de usos.";
        return base(aplicables(c, comprables)).signum() == 0 ? "Este cupón no aplica a los productos de tu carrito." : null;
    }

    private static List<Item> aplicables(Cupon c, List<Item> comprables) { return comprables.stream().filter(i -> c.aplicaA(i.tipografiaId())).toList(); }
    private static BigDecimal base(List<Item> lineas) { return lineas.stream().map(Item::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add); }

    /** RN-2 · Reparte el descuento en proporción a cada producto; la suma da siempre el descuento exacto. */
    static Map<Long, BigDecimal> repartir(Cupon c, List<Item> comprables) {
        List<Item> lineas = aplicables(c, comprables);
        BigDecimal base = base(lineas);
        BigDecimal descuento = (c.getTipo() == Cupon.Tipo.FIJO ? c.getValor()
                : base.multiply(c.getValor()).movePointLeft(2).setScale(0, RoundingMode.HALF_UP)).min(base);
        Map<Long, BigDecimal> partes = new LinkedHashMap<>();
        BigDecimal acumulado = BigDecimal.ZERO, repartido = BigDecimal.ZERO;
        for (Item i : lineas) {
            acumulado = acumulado.add(i.subtotal());
            BigDecimal hasta = descuento.multiply(acumulado).divide(base, 2, RoundingMode.DOWN);
            partes.put(i.id(), hasta.subtract(repartido));
            repartido = hasta;
        }
        return partes;
    }

    private static String descripcion(Cupon c, List<Item> comprables) {
        String valor = c.getTipo() == Cupon.Tipo.PORCENTAJE ? c.getValor().stripTrailingZeros().toPlainString().replace('.', ',') + " % de descuento"
                : "$" + String.format(Locale.of("es", "CO"), "%,.0f", c.getValor()) + " de descuento";
        if (c.getTipografiaIds().isEmpty()) return valor + " en todo el carrito";
        String fuentes = aplicables(c, comprables).stream().map(Item::nombre).distinct().collect(Collectors.joining(", "));
        return valor + (fuentes.isEmpty() ? " en fuentes seleccionadas" : " en " + fuentes);
    }

    private static ResponseStatusException error(HttpStatus status, String mensaje) { return new ResponseStatusException(status, mensaje); }
}
