package com.miproyecto.backend.compra.service;

import com.miproyecto.backend.carrito.dto.CarritoResponse;
import com.miproyecto.backend.carrito.dto.CarritoResponse.Tipo;
import com.miproyecto.backend.carrito.repository.CarritoItemRepository;
import com.miproyecto.backend.carrito.service.CarritoService;
import com.miproyecto.backend.compra.dto.CompraResponse;
import com.miproyecto.backend.compra.model.Compra;
import com.miproyecto.backend.compra.model.Compra.Estado;
import com.miproyecto.backend.compra.model.Compra.MetodoPago;
import com.miproyecto.backend.compra.model.DetalleCompra;
import com.miproyecto.backend.compra.repository.CompraRepository;
import com.miproyecto.backend.compra.repository.DetalleCompraRepository;
import com.miproyecto.backend.compra.wompi.Transaccion;
import com.miproyecto.backend.compra.wompi.WompiClient;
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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** RF-16 · Compras y sus cambios de estado. Todo cambio bloquea antes la fila del cliente, igual que el carrito. */
@Service
@Transactional
public class CompraService {
    static final Duration VIGENCIA = Duration.ofMinutes(30);
    private static final Logger log = LoggerFactory.getLogger(CompraService.class);
    private final CompraRepository compras;
    private final DetalleCompraRepository detalles;
    private final CarritoService carrito;
    private final CarritoItemRepository items;
    private final UsuarioRepository usuarios;
    private final TipografiaRepository tipografias;
    private final VarianteRepository variantes;
    private final LicenciaRepository licencias;
    private final WompiClient wompi;

    public CompraService(CompraRepository compras, DetalleCompraRepository detalles, CarritoService carrito, CarritoItemRepository items,
            UsuarioRepository usuarios, TipografiaRepository tipografias, VarianteRepository variantes, LicenciaRepository licencias, WompiClient wompi) {
        this.compras = compras; this.detalles = detalles; this.carrito = carrito; this.items = items; this.usuarios = usuarios;
        this.tipografias = tipografias; this.variantes = variantes; this.licencias = licencias; this.wompi = wompi;
    }

    public CompraResponse crear(String username, BigDecimal totalMostrado) {
        Usuario usuario = usuarios.findForUpdateByUsername(username).orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "Autenticación requerida"));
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
            anterior.setEstado(Estado.CANCELADA);
        }

        Compra compra = new Compra();
        compra.setUsuario(usuario);
        compra.setTotal(total);
        compra.setReferenciaPago("TTS-" + UUID.randomUUID());
        boolean gratis = total.signum() == 0;                                                                         // RN-12
        String url = gratis ? null : wompi.urlPago(compra.getReferenciaPago(), total, Instant.now().plus(VIGENCIA));
        if (gratis) { compra.setEstado(Estado.PAGADA); compra.setFechaPago(OffsetDateTime.now()); }
        compras.save(compra);
        List<DetalleCompra> lineas = detalles.saveAll(c.items().stream().map(i -> detalle(compra, i)).toList());
        if (gratis) quitarDelCarrito(usuario, lineas);
        return respuesta(compra, lineas, url);
    }

    /** RN-7 a RN-10 · {@code t} viene siempre de una consulta a Wompi, nunca del navegador ni del cuerpo del webhook. */
    public void aplicar(Transaccion t) {
        String username = compras.usernameDeReferencia(t.reference()).orElse(null);
        if (username == null) { log.warn("Transacción de Wompi {} sin compra asociada", t.id()); return; }
        Usuario usuario = usuarios.findForUpdateByUsername(username).orElseThrow();
        Compra compra = compras.findByReferenciaPago(t.reference()).orElseThrow();
        if (!Objects.equals(t.amountInCents(), WompiClient.centavos(compra.getTotal())) || !compra.getMoneda().equals(t.currency())) {
            log.error("La transacción {} no coincide en importe o moneda con la compra {}", t.id(), compra.getCompraId());
            return;
        }
        boolean misma = t.id().equals(compra.getTransaccionId()), pagada = compra.getEstado() == Estado.PAGADA;
        boolean enProceso = compra.getEstado() == Estado.PENDIENTE;
        switch (t.status()) {
            case "APPROVED" -> {
                if (pagada && !misma) log.error("La compra {} recibió un segundo pago: transacción {}", compra.getCompraId(), t.id());
                if (pagada || misma && compra.getEstado() == Estado.CANCELADA) return;
                registrar(compra, t, Estado.PAGADA);
                compra.setFechaPago(OffsetDateTime.now());
                quitarDelCarrito(usuario, detalles.findAllByCompra_CompraIdOrderByDetalleIdAsc(compra.getCompraId()));
            }
            case "PENDING" -> { if (!pagada && (!misma || enProceso)) registrar(compra, t, Estado.PENDIENTE); }
            case "DECLINED", "ERROR" -> {
                boolean otraEnProceso = enProceso && compra.getTransaccionId() != null && !misma;
                if (!pagada && !otraEnProceso) registrar(compra, t, Estado.FALLIDA);
            }
            case "VOIDED" -> { if (misma || !pagada) registrar(compra, t, Estado.CANCELADA); }
            default -> log.warn("Estado de Wompi desconocido: {}", t.status());
        }
    }

    @Transactional(readOnly = true)
    public List<String> transaccionesEnProceso(String username) {
        return compras.findAllByUsuario_UsernameIgnoreCaseAndEstado(username, Estado.PENDIENTE).stream()
                .map(Compra::getTransaccionId).filter(Objects::nonNull).toList();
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
        d.setLicencia(licencias.getReferenceById(i.licenciaId()));
        d.setPrecioBase(i.precioBase());
        d.setPrecioLicencia(i.precioLicencia());
        d.setSubtotal(i.subtotal());
        d.setRegaliaArtista(i.subtotal().multiply(d.getPorcentajeArtista()).movePointLeft(2).setScale(2, RoundingMode.HALF_UP));
        d.setRegaliaCasa(i.subtotal().subtract(d.getRegaliaArtista()));
        return d;
    }

    /** RN-10 · Solo lo comprado: lo que se agregó mientras se pagaba se conserva. */
    private void quitarDelCarrito(Usuario usuario, List<DetalleCompra> comprado) {
        items.deleteAll(items.findAllByUsuario_UsuarioIdOrderByItemIdAsc(usuario.getUsuarioId()).stream()
                .filter(i -> comprado.stream().anyMatch(d -> d.isEsFamilia() == i.esFamilia() && (i.esFamilia()
                        ? d.getTipografia().getTipografiaId().equals(i.getTipografia().getTipografiaId())
                        : d.getVariante().getVarianteId().equals(i.getVariante().getVarianteId())))).toList());
    }

    private static CompraResponse respuesta(Compra c, List<DetalleCompra> lineas, String url) {
        return new CompraResponse(c.getCompraId(), c.getReferenciaPago(), c.getEstado(), c.getTotal(), c.getMetodoPago(), c.getFecha(),
                lineas.stream().map(d -> new CompraResponse.Linea(d.getTipografia().getNombre(),
                        d.isEsFamilia() ? null : d.getVariante().getPeso().getNombre() + (d.getVariante().getEstilo().name().equals("ITALICA") ? " Cursiva" : ""),
                        d.getLicencia().getTipo().name(), d.getSubtotal())).toList(), url);
    }

    private static ResponseStatusException error(HttpStatus status, String mensaje) { return new ResponseStatusException(status, mensaje); }
}
