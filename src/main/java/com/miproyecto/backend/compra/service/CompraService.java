package com.miproyecto.backend.compra.service;

import com.miproyecto.backend.carrito.dto.CarritoResponse;
import com.miproyecto.backend.carrito.dto.CarritoResponse.Tipo;
import com.miproyecto.backend.carrito.repository.CarritoItemRepository;
import com.miproyecto.backend.carrito.service.CarritoService;
import com.miproyecto.backend.compra.dto.CompraResponse;
import com.miproyecto.backend.compra.model.Compra;
import com.miproyecto.backend.compra.model.Compra.Estado;
import com.miproyecto.backend.compra.model.Compra.MetodoPago;
import com.miproyecto.backend.compra.model.CompraEvento;
import com.miproyecto.backend.compra.model.CompraEvento.Origen;
import com.miproyecto.backend.compra.model.DetalleCompra;
import com.miproyecto.backend.compra.repository.CompraEventoRepository;
import com.miproyecto.backend.compra.repository.CompraRepository;
import com.miproyecto.backend.compra.repository.DetalleCompraRepository;
import com.miproyecto.backend.compra.wompi.Transaccion;
import com.miproyecto.backend.compra.wompi.WompiClient;
import com.miproyecto.backend.cupon.service.CuponService;
import com.miproyecto.backend.licencia.repository.LicenciaRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** RF-16 y RF-17 · Compras, sus cambios de estado y su historial. Todo cambio bloquea antes la fila del cliente, igual que el carrito. */
@Service
@Transactional
public class CompraService {
    static final Duration VIGENCIA = Duration.ofMinutes(30);
    /** RF-17 RN-7 y RN-8. */
    static final Duration ESPERA = Duration.ofMinutes(2), SIN_PAGO = Duration.ofHours(1), SEGUIMIENTO = Duration.ofHours(2);
    private static final Logger log = LoggerFactory.getLogger(CompraService.class);
    private final CompraRepository compras;
    private final DetalleCompraRepository detalles;
    private final CompraEventoRepository eventos;
    private final CarritoService carrito;
    private final CarritoItemRepository items;
    private final UsuarioRepository usuarios;
    private final TipografiaRepository tipografias;
    private final VarianteRepository variantes;
    private final LicenciaRepository licencias;
    private final WompiClient wompi;
    private final CuponService cupones;

    public CompraService(CompraRepository compras, DetalleCompraRepository detalles, CompraEventoRepository eventos,
            CarritoService carrito, CarritoItemRepository items, UsuarioRepository usuarios, TipografiaRepository tipografias,
            VarianteRepository variantes, LicenciaRepository licencias, WompiClient wompi, CuponService cupones) {
        this.compras = compras; this.detalles = detalles; this.eventos = eventos; this.carrito = carrito; this.items = items; this.usuarios = usuarios;
        this.tipografias = tipografias; this.variantes = variantes; this.licencias = licencias; this.wompi = wompi; this.cupones = cupones;
    }

    public CompraResponse crear(String username, BigDecimal totalMostrado) {
        Usuario usuario = usuarios.findForUpdateByUsername(username).orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "Autenticación requerida"));
        cupones.bloquear(usuario.getUsuarioId());                                                                     // RF-19 RN-7
        CarritoResponse c = carrito.ver(username);
        if (c.items().isEmpty()) throw error(HttpStatus.BAD_REQUEST, "Tu carrito está vacío");
        if (c.items().stream().anyMatch(i -> i.aviso() != null))
            throw error(HttpStatus.CONFLICT, "Revisa los productos con aviso antes de pagar.");
        BigDecimal total = c.resumen().total();
        if (total.compareTo(totalMostrado) != 0)
            throw error(HttpStatus.CONFLICT, "El total cambió. Revisa tu carrito antes de pagar.");
        for (Compra anterior : compras.findAllByUsuario_UsernameIgnoreCaseAndEstado(username, Estado.PENDIENTE)) {      // RN-11
            if (anterior.getTransaccionId() != null)
                throw error(HttpStatus.CONFLICT, "Tienes un pago en proceso. Espera a que se confirme antes de iniciar otro.");
            cambiar(anterior, Estado.CANCELADA, "Reemplazada por una compra nueva", Origen.TIENDA);
        }

        Compra compra = new Compra();
        compra.setUsuario(usuario);
        compra.setTotal(total);
        if (c.cupon() != null && c.cupon().aviso() == null) compra.setCupon(c.cupon().id(), c.cupon().codigo(), c.resumen().descuento());
        compra.setReferenciaPago("TTS-" + UUID.randomUUID());
        boolean gratis = total.signum() == 0;                                                                         // RN-12
        String url = gratis ? null : wompi.urlPago(compra.getReferenciaPago(), total, Instant.now().plus(VIGENCIA));
        compras.save(compra);                                                                                         // RF-17 RN-1
        eventos.save(new CompraEvento(compra, null, Origen.TIENDA, null, null, "Compra creada"));
        List<DetalleCompra> lineas = detalles.saveAll(c.items().stream().map(i -> detalle(compra, i)).toList());
        if (gratis) {
            compra.setFechaPago(OffsetDateTime.now());
            cambiar(compra, Estado.PAGADA, compra.getCuponId() == null ? "Compra gratuita" : "Cubierta por el cupón", Origen.TIENDA);
            quitarDelCarrito(usuario, compra, lineas);
        }
        return respuesta(compra, lineas, url);
    }

    /** RN-7 a RN-10 · {@code t} viene siempre de una consulta a Wompi, nunca del navegador ni del cuerpo del webhook. */
    public void aplicar(Transaccion t, Origen origen) {
        String username = compras.usernameDeReferencia(t.reference()).orElse(null);
        if (username == null) { log.warn("Transacción de Wompi {} sin compra asociada", t.id()); return; }
        Usuario usuario = usuarios.findForUpdateByUsername(username).orElseThrow();
        if (eventos.existsByTransaccionIdAndEstadoPasarela(t.id(), t.status())) return;                               // RF-17 RN-5
        Compra compra = compras.findByReferenciaPago(t.reference()).orElseThrow();
        Estado anterior = compra.getEstado(), nuevo = null;
        String motivo = "No cambia la compra";
        boolean misma = t.id().equals(compra.getTransaccionId()), pagada = anterior == Estado.PAGADA;
        boolean otraEnProceso = anterior == Estado.PENDIENTE && compra.getTransaccionId() != null && !misma;

        if (!Objects.equals(t.amountInCents(), WompiClient.centavos(compra.getTotal())) || !compra.getMoneda().equals(t.currency())) {
            log.error("La transacción {} no coincide en importe o moneda con la compra {}", t.id(), compra.getCompraId());
            motivo = "Importe o moneda distintos a los de la compra";
        } else switch (String.valueOf(t.status())) {
            case "APPROVED" -> {
                if (pagada && !misma) {
                    log.error("La compra {} recibió un segundo pago: transacción {}", compra.getCompraId(), t.id());
                    motivo = "Segundo pago de una compra ya pagada";
                } else if (!pagada && !(misma && anterior == Estado.CANCELADA)) nuevo = Estado.PAGADA;
            }
            case "PENDING" -> { if (!pagada && (!misma || anterior == Estado.PENDIENTE)) nuevo = Estado.PENDIENTE; }
            case "DECLINED", "ERROR" -> { if (!pagada && !otraEnProceso) nuevo = Estado.FALLIDA; }
            case "VOIDED" -> { if (misma || !pagada && !otraEnProceso) nuevo = Estado.CANCELADA; }                    // RF-17 RN-10
            default -> { log.warn("Estado de Wompi desconocido: {}", t.status()); return; }
        }
        if (nuevo != null) { registrar(compra, t, nuevo); motivo = null; }
        if (nuevo == Estado.PAGADA) {
            compra.setFechaPago(OffsetDateTime.now());
            quitarDelCarrito(usuario, compra, detalles.findAllByCompra_CompraIdOrderByDetalleIdAsc(compra.getCompraId()));
        }
        eventos.save(new CompraEvento(compra, anterior, origen, t.id(), t.status(), motivo));                         // RF-17 RN-2 y RN-3
    }

    /** Lo necesario para buscar una compra en Wompi sin dejar filas bloqueadas. {@code vencida} = ya no se puede empezar a pagar. */
    public record EnRevision(Long id, String referencia, String transaccionId, boolean vencida) {}

    @Transactional(readOnly = true)
    public List<EnRevision> pendientes(String username) {
        return compras.findAllByUsuario_UsernameIgnoreCaseAndEstado(username, Estado.PENDIENTE).stream().map(CompraService::enRevision).toList();
    }

    /** RF-17 RN-7. */
    @Transactional(readOnly = true)
    public List<EnRevision> porRevisar() {
        OffsetDateTime ahora = OffsetDateTime.now();
        return compras.porRevisar(ahora.minus(SEGUIMIENTO), ahora.minus(ESPERA), Limit.of(100)).stream().map(CompraService::enRevision).toList();
    }

    private static EnRevision enRevision(Compra c) {
        return new EnRevision(c.getCompraId(), c.getReferenciaPago(), c.getTransaccionId(), c.getFecha().isBefore(OffsetDateTime.now().minus(SIN_PAGO)));
    }

    /** RF-17 RN-8 · Solo después de comprobar en Wompi que no hay ningún pago. */
    public void cancelarSinPago(String referencia) {
        String username = compras.usernameDeReferencia(referencia).orElseThrow();
        usuarios.findForUpdateByUsername(username).orElseThrow();
        Compra compra = compras.findByReferenciaPago(referencia).orElseThrow();
        if (compra.getEstado() == Estado.PENDIENTE && compra.getTransaccionId() == null)
            cambiar(compra, Estado.CANCELADA, "Venció sin ningún pago", Origen.REVISION);
    }

    @Transactional(readOnly = true)
    public CompraResponse ver(String username, Long id) { return propia(compras.findByCompraIdAndUsuario_UsernameIgnoreCase(id, username)); }

    @Transactional(readOnly = true)
    public CompraResponse verPorReferencia(String username, String referencia) {
        return propia(compras.findByReferenciaPagoAndUsuario_UsernameIgnoreCase(referencia, username));
    }

    private CompraResponse propia(Optional<Compra> compra) {
        Compra c = compra.orElseThrow(() -> error(HttpStatus.NOT_FOUND, "No encontramos esta compra"));
        return respuesta(c, detalles.findAllByCompra_CompraIdOrderByDetalleIdAsc(c.getCompraId()), null);
    }

    /** RF-17 RN-2 · Cambio decidido por la tienda, con su historial. */
    private void cambiar(Compra compra, Estado nuevo, String motivo, Origen origen) {
        Estado anterior = compra.getEstado();
        compra.setEstado(nuevo);
        eventos.save(new CompraEvento(compra, anterior, origen, null, null, motivo));
    }

    private static void registrar(Compra compra, Transaccion t, Estado estado) {
        compra.setTransaccionId(t.id());
        compra.setEstado(estado);
        compra.setMetodoPago(switch (t.paymentMethodType() == null ? "" : t.paymentMethodType()) {
            case "CARD" -> MetodoPago.TARJETA;
            case "PSE" -> MetodoPago.PSE;
            case "NEQUI" -> MetodoPago.NEQUI;
            default -> null;
        });
    }

    /** RN-4. */
    private DetalleCompra detalle(Compra compra, CarritoResponse.Item i) {
        DetalleCompra d = new DetalleCompra();
        d.setCompra(compra);
        d.setTipografia(tipografias.getReferenceById(i.tipografiaId()));
        d.setEsFamilia(i.tipo() == Tipo.FAMILIA);
        if (!d.isEsFamilia()) d.setVariante(variantes.getReferenceById(i.pesos().get(0).id()));
        i.pesos().forEach(p -> d.getPesos().add(variantes.getReferenceById(p.id())));                                 // RF-24 RN-2
        d.setLicencia(licencias.getReferenceById(i.licenciaId()));
        d.setPrecioBase(i.precioBase());
        d.setPrecioLicencia(i.precioLicencia());
        d.setDescuento(i.descuento());
        d.setSubtotal(i.subtotal().subtract(i.descuento()));
        d.setRegaliaArtista(d.getSubtotal().multiply(d.getPorcentajeArtista()).movePointLeft(2).setScale(2, RoundingMode.HALF_UP));
        d.setRegaliaCasa(d.getSubtotal().subtract(d.getRegaliaArtista()));
        return d;
    }

    /** RN-10 · Solo lo comprado: lo que se agregó mientras se pagaba se conserva. */
    private void quitarDelCarrito(Usuario usuario, Compra compra, List<DetalleCompra> comprado) {
        cupones.usado(usuario.getUsuarioId(), compra.getCuponId());                                                   // RF-19 RN-10
        items.deleteAll(items.findAllByUsuario_UsuarioIdOrderByItemIdAsc(usuario.getUsuarioId()).stream()
                .filter(i -> comprado.stream().anyMatch(d -> d.isEsFamilia() == i.esFamilia() && (i.esFamilia()
                        ? d.getTipografia().getTipografiaId().equals(i.getTipografia().getTipografiaId())
                        : d.getVariante().getVarianteId().equals(i.getVariante().getVarianteId())))).toList());
    }

    private static CompraResponse respuesta(Compra c, List<DetalleCompra> lineas, String url) {
        return new CompraResponse(c.getCompraId(), c.getReferenciaPago(), c.getEstado(), c.getTotal(), c.getMetodoPago(), c.getFecha(),
                lineas.stream().map(d -> new CompraResponse.Linea(d.getTipografia().getNombre(),
                        d.isEsFamilia() ? null : d.getVariante().getPeso().getNombre() + (d.getVariante().getEstilo().name().equals("ITALICA") ? " Cursiva" : ""),
                        d.getLicencia().getTipo().name(), d.getSubtotal().add(d.getDescuento()))).toList(),
                c.getCuponCodigo(), c.getDescuento(), url);
    }

    private static ResponseStatusException error(HttpStatus status, String mensaje) { return new ResponseStatusException(status, mensaje); }
}
