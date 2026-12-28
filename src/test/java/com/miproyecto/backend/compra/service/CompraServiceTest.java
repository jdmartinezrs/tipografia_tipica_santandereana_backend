package com.miproyecto.backend.compra.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.carrito.dto.CarritoResponse;
import com.miproyecto.backend.carrito.dto.CarritoResponse.Tipo;
import com.miproyecto.backend.carrito.model.CarritoItem;
import com.miproyecto.backend.carrito.repository.CarritoItemRepository;
import com.miproyecto.backend.carrito.service.CarritoService;
import com.miproyecto.backend.compra.dto.CompraResponse;
import com.miproyecto.backend.compra.model.Compra;
import com.miproyecto.backend.compra.model.Compra.Estado;
import com.miproyecto.backend.compra.model.Compra.MetodoPago;
import com.miproyecto.backend.compra.model.CompraEvento;
import com.miproyecto.backend.compra.model.CompraEvento.Origen;
import com.miproyecto.backend.compra.model.DetalleCompra;
import com.miproyecto.backend.compra.repository.*;
import com.miproyecto.backend.compra.wompi.Transaccion;
import com.miproyecto.backend.compra.wompi.WompiClient;
import com.miproyecto.backend.cupon.service.CuponService;
import com.miproyecto.backend.licencia.model.Licencia;
import com.miproyecto.backend.licencia.repository.LicenciaRepository;
import com.miproyecto.backend.peso.model.Peso;
import com.miproyecto.backend.tipografia.model.*;
import com.miproyecto.backend.tipografia.repository.*;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** RF-16 (docs/specs/RF-16-pagos.md). Carrito: familia 50 + 15 y peso suelto 25,55. Total 90,55. */
class CompraServiceTest {
    private final CompraRepository compras = mock(CompraRepository.class);
    private final DetalleCompraRepository detalles = mock(DetalleCompraRepository.class);
    private final CompraEventoRepository eventos = mock(CompraEventoRepository.class);
    private final List<CompraEvento> historial = new ArrayList<>();
    private final CarritoService carrito = mock(CarritoService.class);
    private final CarritoItemRepository items = mock(CarritoItemRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final TipografiaRepository tipografias = mock(TipografiaRepository.class);
    private final VarianteRepository variantes = mock(VarianteRepository.class);
    private final LicenciaRepository licencias = mock(LicenciaRepository.class);
    private final CuponService cupones = mock(CuponService.class);
    private final WompiClient wompi = mock(WompiClient.class);
    private final CompraService service = new CompraService(compras, detalles, eventos, carrito, items, usuarios, tipografias, variantes, licencias, wompi, cupones);
    private final Usuario ana = mock(Usuario.class);
    private final Tipografia londrina = fuente(1, "Londrina"), otra = fuente(2, "Otra");
    private final Variante shadow = mock(Variante.class), agregadoDespues = mock(Variante.class);
    private final Licencia comercial = mock(Licencia.class);
    private final List<DetalleCompra> guardados = new ArrayList<>();
    private final List<Estado> alGuardar = new ArrayList<>();
    private List<CarritoItem> enCarrito;
    private Compra compra;

    @BeforeEach void setup() {
        when(ana.getUsuarioId()).thenReturn(1L);
        when(usuarios.findForUpdateByUsername("ana")).thenReturn(Optional.of(ana));
        Peso regular = mock(Peso.class);
        when(regular.getNombre()).thenReturn("Regular");
        when(shadow.getVarianteId()).thenReturn(11L);
        when(shadow.getPeso()).thenReturn(regular);
        when(shadow.getEstilo()).thenReturn(Estilo.ITALICA);
        when(agregadoDespues.getVarianteId()).thenReturn(99L);
        when(comercial.getTipo()).thenReturn(Licencia.Tipo.COMERCIAL);
        when(variantes.getReferenceById(11L)).thenReturn(shadow);
        when(licencias.getReferenceById(2L)).thenReturn(comercial);
        when(compras.save(any())).thenAnswer(x -> { compra = x.getArgument(0); alGuardar.add(compra.getEstado()); return compra; });
        when(eventos.save(any())).thenAnswer(x -> { historial.add(x.getArgument(0)); return x.getArgument(0); });
        when(eventos.existsByTransaccionIdAndEstadoPasarela(any(), any())).thenAnswer(x -> historial.stream()
                .anyMatch(e -> x.getArgument(0).equals(e.getTransaccionId()) && x.getArgument(1).equals(e.getEstadoPasarela())));
        when(detalles.saveAll(any())).thenAnswer(x -> { guardados.addAll(x.getArgument(0)); return guardados; });
        when(detalles.findAllByCompra_CompraIdOrderByDetalleIdAsc(any())).thenReturn(guardados);
        when(compras.usernameDeReferencia(any())).thenAnswer(x -> esLaCompra(x.getArgument(0)) ? Optional.of("ana") : Optional.empty());
        when(compras.findByReferenciaPago(any())).thenAnswer(x -> esLaCompra(x.getArgument(0)) ? Optional.of(compra) : Optional.empty());
        when(wompi.urlPago(any(), any(), any())).thenReturn("https://checkout.wompi.co/p/?x=1");
        enCarrito = List.of(new CarritoItem(ana, londrina, null, comercial), new CarritoItem(ana, otra, shadow, comercial),
                new CarritoItem(ana, otra, agregadoDespues, comercial));
        when(items.findAllByUsuario_UsuarioIdOrderByItemIdAsc(1L)).thenReturn(enCarrito);
        conCarrito("90.55", item(Tipo.FAMILIA, 1, "50", "15", null), item(Tipo.PESO, 2, "25.55", "0", null));
    }

    private boolean esLaCompra(String referencia) { return compra != null && compra.getReferenciaPago().equals(referencia); }

    // RN-1, RN-2 y RN-4
    @Test void creaLaCompraConLosImportesDelServidor() {
        CompraResponse r = iniciar("90.55");
        assertEquals("https://checkout.wompi.co/p/?x=1", r.urlPago());
        assertEquals(Estado.PENDIENTE, r.estado());
        assertEquals(new BigDecimal("90.55"), compra.getTotal());
        assertTrue(compra.getReferenciaPago().matches("TTS-[0-9a-f-]{36}"));
        assertEquals(List.of("Londrina", "Otra"), r.items().stream().map(CompraResponse.Linea::nombre).toList());
        assertEquals(Arrays.asList(null, "Regular Cursiva"), r.items().stream().map(CompraResponse.Linea::peso).toList());
        DetalleCompra familia = guardados.get(0), peso = guardados.get(1);
        assertNull(familia.getVariante());
        assertEquals(new BigDecimal("39.00"), familia.getRegaliaArtista());
        assertEquals(new BigDecimal("15.33"), peso.getRegaliaArtista());                   // 60 % · 15,33
        assertEquals(new BigDecimal("10.22"), peso.getRegaliaCasa());                       // la suma siempre da el subtotal
        verify(items, never()).deleteAll(any());
        var orden = inOrder(usuarios, carrito);
        orden.verify(usuarios).findForUpdateByUsername("ana");
        orden.verify(carrito).ver("ana");
    }

    // RF-24 RN-2
    @Test void guardaLosPesosQueTeniaLaFamiliaAlComprar() {
        when(variantes.getReferenceById(99L)).thenReturn(agregadoDespues);
        CarritoResponse.Item f = item(Tipo.FAMILIA, 1, "50", "15", null);
        List<CarritoResponse.Peso> pesos = List.of(f.pesos().get(0), new CarritoResponse.Peso(99L, "Bold", (short) 700, "NORMAL", null));
        conCarrito("90.55", new CarritoResponse.Item(1L, Tipo.FAMILIA, 1L, "x", "x", "x", pesos, List.of(), 2L, f.precioBase(), null, 0,
                f.precioLicencia(), f.subtotal(), BigDecimal.ZERO, null), item(Tipo.PESO, 2, "25.55", "0", null));
        iniciar("90.55");
        assertEquals(java.util.Set.of(shadow, agregadoDespues), guardados.get(0).getPesos());
        assertEquals(java.util.Set.of(shadow), guardados.get(1).getPesos());
    }

    // RN-2 y RN-3
    @Test void rechazaUnTotalDistintoUnCarritoVacioOConAvisos() {
        assertError(409, () -> iniciar("1"));
        conCarrito("0");
        assertError(400, () -> iniciar("0"));
        conCarrito("65", item(Tipo.FAMILIA, 1, "50", "15", null), item(Tipo.PESO, 2, "0", "0", "No disponible"));
        assertError(409, () -> iniciar("65"));
        verify(compras, never()).save(any());
    }

    // RN-12
    @Test void loGratuitoQuedaPagadoSinPasarela() {
        conCarrito("0", item(Tipo.FAMILIA, 1, "0", "0", null));
        CompraResponse r = iniciar("0.00");
        assertEquals(Estado.PAGADA, r.estado());
        assertNull(r.urlPago());
        assertNotNull(compra.getFechaPago());
        assertEquals(List.of(Estado.PENDIENTE), alGuardar);                                // RF-17 RN-1
        assertHistorial("null>PENDIENTE TIENDA Compra creada", "PENDIENTE>PAGADA TIENDA Compra gratuita");
        verifyNoInteractions(wompi);
        verify(items).deleteAll(List.of(enCarrito.get(0)));
    }

    // RF-19 RN-7, RN-10 y RN-11
    @Test void laCompraGuardaElCuponYReparteSobreLoCobrado() {
        conCupon("20", "65", item(Tipo.FAMILIA, 1, "70", "15", null).conDescuento(new BigDecimal("20")));
        CompraResponse r = iniciar("65");
        DetalleCompra d = guardados.get(0);
        assertEquals("PROMO", r.cupon());
        assertEquals(new BigDecimal("20"), r.descuento());
        assertEquals(new BigDecimal("85"), r.items().get(0).subtotal());                    // antes del cupón
        assertEquals(new BigDecimal("65"), d.getSubtotal());
        assertEquals(new BigDecimal("39.00"), d.getRegaliaArtista());
        assertEquals(new BigDecimal("26.00"), d.getRegaliaCasa());
        verify(wompi).urlPago(any(), eq(new BigDecimal("65")), any());
        var orden = inOrder(cupones, carrito);
        orden.verify(cupones).bloquear(1L);
        orden.verify(carrito).ver("ana");
        verify(cupones, never()).usado(any(), any());
        service.aplicar(new Transaccion("t-1", "APPROVED", compra.getReferenciaPago(), 6500L, "COP", "PSE"), Origen.WEBHOOK);
        verify(cupones).usado(1L, 7L);
    }

    // RF-19 RN-12
    @Test void unCuponQueCubreTodoNoPasaPorLaPasarela() {
        conCupon("65", "0", item(Tipo.FAMILIA, 1, "50", "15", null).conDescuento(new BigDecimal("65")));
        assertEquals(Estado.PAGADA, iniciar("0").estado());
        assertHistorial("null>PENDIENTE", "PENDIENTE>PAGADA TIENDA Cubierta por el cupón");
        verify(cupones).usado(1L, 7L);
        verifyNoInteractions(wompi);
    }

    // RF-19 RN-5
    @Test void unCuponConAvisoNoSeRegistra() {
        BigDecimal cero = BigDecimal.ZERO;
        when(carrito.ver("ana")).thenReturn(new CarritoResponse(List.of(item(Tipo.FAMILIA, 1, "50", "15", null)), List.of(),
                new CarritoResponse.Resumen(1, cero, cero, cero, cero, new BigDecimal("65")), List.of(),
                new CarritoResponse.CuponAplicado(7L, "PROMO", "x", "Este cupón ya venció.")));
        assertNull(iniciar("65").cupon());
        assertNull(compra.getCuponId());
    }

    // RN-11
    @Test void noInicioOtroPagoConUnoEnProceso() {
        Compra abandonada = new Compra(), enProceso = new Compra();
        when(compras.findAllByUsuario_UsernameIgnoreCaseAndEstado("ana", Estado.PENDIENTE)).thenReturn(List.of(abandonada));
        iniciar("90.55");
        assertEquals(Estado.CANCELADA, abandonada.getEstado());
        enProceso.setTransaccionId("t-0");
        when(compras.findAllByUsuario_UsernameIgnoreCaseAndEstado("ana", Estado.PENDIENTE)).thenReturn(List.of(enProceso));
        assertError(409, () -> iniciar("90.55"));
        assertEquals(List.of("t-0"), service.pendientes("ana").stream().map(CompraService.EnRevision::transaccionId).toList());
        assertHistorial("PENDIENTE>CANCELADA TIENDA Reemplazada por una compra nueva", "null>PENDIENTE");
    }

    // RN-8 y RN-10
    @Test void unPagoAprobadoMarcaLaCompraYQuitaSoloLoComprado() {
        iniciar("90.55");
        aplicar("t-1", "APPROVED");
        assertEquals(Estado.PAGADA, compra.getEstado());
        assertEquals(MetodoPago.NEQUI, compra.getMetodoPago());
        assertEquals("t-1", compra.getTransaccionId());
        assertNotNull(compra.getFechaPago());
        verify(items).deleteAll(enCarrito.subList(0, 2));
        aplicar("t-1", "APPROVED");                                                        // RN-9: repetido
        verify(items, times(1)).deleteAll(any());
    }

    // RN-8
    @Test void otroImporteMonedaOReferenciaNoPaganLaCompra() {
        iniciar("90.55");
        String ref = compra.getReferenciaPago();
        service.aplicar(new Transaccion("t-1", "APPROVED", ref, 100L, "COP", "CARD"), Origen.WEBHOOK);
        service.aplicar(new Transaccion("t-1", "APPROVED", ref, 9055L, "USD", "CARD"), Origen.WEBHOOK);
        service.aplicar(new Transaccion("t-1", "APPROVED", ref, null, "COP", "CARD"), Origen.WEBHOOK);
        service.aplicar(new Transaccion("t-1", "APPROVED", "ajena", 9055L, "COP", "CARD"), Origen.WEBHOOK);
        assertEquals(Estado.PENDIENTE, compra.getEstado());
        assertNull(compra.getTransaccionId());
    }

    // RN-9
    @Test void losAvisosAtrasadosNoDeshacenUnPago() {
        iniciar("90.55");
        aplicar("t-1", "DECLINED");
        assertEquals(Estado.FALLIDA, compra.getEstado());
        verify(items, never()).deleteAll(any());
        aplicar("t-1", "PENDING");
        assertEquals(Estado.FALLIDA, compra.getEstado());
        aplicar("t-2", "PENDING");                                                         // reintento en la pasarela
        assertEquals(Estado.PENDIENTE, compra.getEstado());
        aplicar("t-1", "DECLINED");
        assertEquals("t-2", compra.getTransaccionId());
        aplicar("t-2", "APPROVED");
        for (String estado : List.of("DECLINED", "VOIDED", "PENDING")) aplicar("t-1", estado);
        aplicar("t-2", "PENDING");
        assertEquals(Estado.PAGADA, compra.getEstado());
        aplicar("t-2", "VOIDED");
        assertEquals(Estado.CANCELADA, compra.getEstado());
        aplicar("t-2", "APPROVED");
        assertEquals(Estado.CANCELADA, compra.getEstado());
    }

    // RN-11: el dinero recibido cuenta aunque se hubiera iniciado otra compra
    @Test void unaCompraReemplazadaQueSePagaCuenta() {
        iniciar("90.55");
        compra.setEstado(Estado.CANCELADA);
        aplicar("t-1", "APPROVED");
        assertEquals(Estado.PAGADA, compra.getEstado());
    }

    // RF-17 RN-2, RN-3 y RN-5
    @Test void elHistorialGuardaCadaIntentoUnaSolaVez() {
        iniciar("90.55");
        aplicar("t-1", "DECLINED");
        aplicar("t-1", "DECLINED");
        aplicar("t-2", "PENDING");
        aplicar("t-2", "APPROVED");
        aplicar("t-2", "APPROVED");
        aplicar("t-3", "APPROVED");
        service.aplicar(new Transaccion("t-4", "APPROVED", compra.getReferenciaPago(), 100L, "COP", "CARD"), Origen.REVISION);
        assertHistorial("null>PENDIENTE TIENDA Compra creada", "PENDIENTE>FALLIDA WEBHOOK t-1 DECLINED", "FALLIDA>PENDIENTE WEBHOOK t-2 PENDING",
                "PENDIENTE>PAGADA WEBHOOK t-2 APPROVED", "PAGADA>PAGADA WEBHOOK t-3 APPROVED Segundo pago de una compra ya pagada",
                "PAGADA>PAGADA REVISION t-4 APPROVED Importe o moneda distintos a los de la compra");
        assertEquals("t-2", compra.getTransaccionId());
    }

    // RF-17 RN-8
    @Test void soloSeCancelaLoQueNoTieneNingunPago() {
        iniciar("90.55");
        service.cancelarSinPago(compra.getReferenciaPago());
        assertEquals(Estado.CANCELADA, compra.getEstado());
        assertHistorial("null>PENDIENTE", "PENDIENTE>CANCELADA REVISION Venció sin ningún pago");
        iniciar("90.55");
        aplicar("t-1", "PENDING");
        service.cancelarSinPago(compra.getReferenciaPago());
        assertEquals(Estado.PENDIENTE, compra.getEstado());
    }

    // RF-17 RN-10
    @Test void laAnulacionDeOtraTransaccionNoInterrumpeElPago() {
        iniciar("90.55");
        aplicar("t-2", "PENDING");
        aplicar("t-1", "VOIDED");
        assertEquals(Estado.PENDIENTE, compra.getEstado());
        assertEquals("t-2", compra.getTransaccionId());
    }

    // RN-13
    @Test void soloSeVenLasComprasPropias() {
        assertError(404, () -> service.ver("luis", 5L));
        assertError(404, () -> service.verPorReferencia("luis", "TTS-1"));
    }

    /** Cada texto debe ser el comienzo del evento correspondiente. */
    private void assertHistorial(String... esperado) {
        List<String> real = historial.stream().map(e -> java.util.stream.Stream.of(e.getEstadoAnterior() + ">" + e.getEstadoNuevo(), e.getOrigen(),
                e.getTransaccionId(), e.getEstadoPasarela(), e.getMotivo()).filter(Objects::nonNull).map(Object::toString)
                .collect(java.util.stream.Collectors.joining(" "))).toList();
        assertEquals(esperado.length, real.size(), real::toString);
        for (int i = 0; i < esperado.length; i++) assertTrue(real.get(i).startsWith(esperado[i]), real.get(i));
    }

    private CompraResponse iniciar(String total) { return service.crear("ana", new BigDecimal(total)); }
    private void aplicar(String id, String estado) { service.aplicar(new Transaccion(id, estado, compra.getReferenciaPago(), 9055L, "COP", "NEQUI"), Origen.WEBHOOK); }

    private Tipografia fuente(long id, String nombre) {
        Tipografia t = mock(Tipografia.class);
        when(t.getTipografiaId()).thenReturn(id);
        when(t.getNombre()).thenReturn(nombre);
        when(tipografias.getReferenceById(id)).thenReturn(t);
        return t;
    }

    private void conCarrito(String total, CarritoResponse.Item... lineas) {
        BigDecimal cero = BigDecimal.ZERO;
        when(carrito.ver("ana")).thenReturn(new CarritoResponse(List.of(lineas), List.of(),
                new CarritoResponse.Resumen(lineas.length, cero, cero, cero, cero, new BigDecimal(total)), List.of(), null));
    }

    private void conCupon(String descuento, String total, CarritoResponse.Item... lineas) {
        BigDecimal cero = BigDecimal.ZERO;
        when(carrito.ver("ana")).thenReturn(new CarritoResponse(List.of(lineas), List.of(),
                new CarritoResponse.Resumen(lineas.length, cero, cero, cero, new BigDecimal(descuento), new BigDecimal(total)), List.of(),
                new CarritoResponse.CuponAplicado(7L, "PROMO", "x", null)));
    }

    private static CarritoResponse.Item item(Tipo tipo, long fuente, String base, String extra, String aviso) {
        BigDecimal b = new BigDecimal(base), e = new BigDecimal(extra);
        return new CarritoResponse.Item(1L, tipo, fuente, "x", "x", "x", List.of(new CarritoResponse.Peso(11L, "Regular", (short) 400, "NORMAL", null)),
                List.of(), 2L, b, null, 0, e, b.add(e), BigDecimal.ZERO, aviso);
    }

    private static void assertError(int status, org.junit.jupiter.api.function.Executable accion) {
        assertEquals(status, assertThrows(ResponseStatusException.class, accion).getStatusCode().value());
    }
}
