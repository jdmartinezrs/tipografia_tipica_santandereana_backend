package com.miproyecto.backend.carrito.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.carrito.dto.CarritoItemRequest;
import com.miproyecto.backend.carrito.dto.CarritoResponse;
import com.miproyecto.backend.carrito.dto.CarritoResponse.Tipo;
import com.miproyecto.backend.carrito.model.CarritoItem;
import com.miproyecto.backend.carrito.repository.CarritoItemRepository;
import com.miproyecto.backend.categoria.model.Categoria;
import com.miproyecto.backend.cupon.service.CuponService;
import com.miproyecto.backend.licencia.model.Licencia;
import com.miproyecto.backend.licencia.repository.LicenciaRepository;
import com.miproyecto.backend.peso.model.Peso;
import com.miproyecto.backend.tipografia.model.*;
import com.miproyecto.backend.tipografia.repository.*;
import com.miproyecto.backend.tipografia.service.CatalogoService;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** RF-12 a RF-15 (docs/specs/RF-12-15-carrito.md). Londrina: 30 + 25 + 20, familia 50. Comercial: +15. */
class CarritoServiceTest {
    private static final long PERSONAL = 1, COMERCIAL = 2, WEB = 3;
    private final CarritoItemRepository items = mock(CarritoItemRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final TipografiaRepository tipografias = mock(TipografiaRepository.class);
    private final VarianteRepository variantes = mock(VarianteRepository.class);
    private final FontFileRepository archivos = mock(FontFileRepository.class);
    private final LicenciaRepository licencias = mock(LicenciaRepository.class);
    private final CuponService cupones = mock(CuponService.class);
    private final CarritoService service = new CarritoService(items, usuarios, tipografias, variantes, licencias,
            new CatalogoService(tipografias, variantes, archivos, licencias), cupones);
    private final List<CarritoItem> guardados = new ArrayList<>();
    private final Tipografia londrina = mock(Tipografia.class);
    private final Usuario ana = usuario(1), luis = usuario(2);
    private final Variante outline = variante(10, 300, "30"), shadow = variante(11, 400, "25"), sketch = variante(12, 700, "20");
    private final List<Licencia> activas = new ArrayList<>(List.of(licencia(PERSONAL, Licencia.Tipo.PERSONAL, "0"),
            licencia(COMERCIAL, Licencia.Tipo.COMERCIAL, "15"), licencia(WEB, Licencia.Tipo.WEB, "8")));
    private long secuencia = 100;

    @BeforeEach void setup() {
        for (var u : Map.of("ana", ana, "luis", luis).entrySet()) {
            when(usuarios.findForUpdateByUsername(u.getKey())).thenReturn(Optional.of(u.getValue()));
            when(usuarios.findByUsernameIgnoreCase(u.getKey())).thenReturn(Optional.of(u.getValue()));
        }
        Categoria display = new Categoria("Display");
        display.setEstado(Categoria.Estado.ACTIVA);
        when(londrina.getTipografiaId()).thenReturn(1L);
        when(londrina.getNombre()).thenReturn("Londrina");
        when(londrina.getEstado()).thenReturn(Tipografia.Estado.PUBLICADA);
        when(londrina.getArtista()).thenReturn(new Artista("Roda Bole"));
        when(londrina.getCategoria()).thenReturn(display);
        when(londrina.getPrecioFamilia()).thenReturn(new BigDecimal("50"));
        when(tipografias.findById(1L)).thenReturn(Optional.of(londrina));
        when(tipografias.getReferenceById(1L)).thenReturn(londrina);
        enVenta(outline, shadow, sketch);
        for (Variante v : List.of(outline, shadow, sketch)) when(variantes.getReferenceById(v.getVarianteId())).thenReturn(v);
        for (Licencia l : List.copyOf(activas)) when(licencias.getReferenceById(l.getLicenciaId())).thenReturn(l);
        when(licencias.findAllByEstadoOrderByPrecioExtraAscLicenciaIdAsc(Licencia.Estado.ACTIVA)).thenAnswer(x -> List.copyOf(activas));

        when(items.findAllByUsuario_UsuarioIdOrderByItemIdAsc(anyLong())).thenAnswer(x -> guardados.stream()
                .filter(i -> i.getUsuario().getUsuarioId().equals(x.getArgument(0))).toList());
        when(items.findByItemIdAndUsuario_UsuarioId(anyLong(), anyLong())).thenAnswer(x -> guardados.stream()
                .filter(i -> i.getItemId().equals(x.getArgument(0)) && i.getUsuario().getUsuarioId().equals(x.getArgument(1))).findFirst());
        when(items.save(any())).thenAnswer(x -> {
            CarritoItem i = x.getArgument(0);
            ReflectionTestUtils.setField(i, "itemId", secuencia++);
            guardados.add(i);
            return i;
        });
        doAnswer(x -> guardados.remove((CarritoItem) x.getArgument(0))).when(items).delete(any());
        doAnswer(x -> { ((Iterable<CarritoItem>) x.getArgument(0)).forEach(guardados::remove); return null; }).when(items).deleteAll(any());
    }

    // RF-19
    @Test void elCuponDescuentaDelTotalYSoloMiraLoComprable() {
        var c = pesos(COMERCIAL, 11, 12);
        long primero = c.items().get(0).id();
        when(cupones.delCarrito(eq(1L), any())).thenReturn(Optional.of(new CuponService.Resultado(
                new CarritoResponse.CuponAplicado(7L, "PROMO", "x", null), Map.of(primero, new BigDecimal("10")))));
        c = service.aplicarCupon("ana", "promo");
        assertEquals("PROMO", c.cupon().codigo());
        assertValor("10", c.items().get(0).descuento());
        assertValor("40", c.items().get(0).subtotal());
        assertValor("10", c.resumen().descuento());
        assertValor("65", c.resumen().total());                                                        // 45 + 30 - 10
        enVenta(outline, shadow);                                                                       // el peso 12 deja de venderse
        service.aplicarCupon("ana", "promo");
        verify(cupones).aplicar(eq(1L), eq("promo"), argThat(l -> l.size() == 1));
        service.quitarCupon("ana");
        verify(cupones).quitar(1L);
    }

    // RF-12 · RN-2 y RN-8: el extra se suma por cada peso
    @Test void agregaPesosConSuLicencia() {
        var c = pesos(COMERCIAL, 11, 12);
        assertEquals(2, c.items().size());
        var i = c.items().get(0);
        assertEquals(Tipo.PESO, i.tipo());
        assertEquals("Londrina", i.nombre());
        assertEquals("Peso 400", i.pesos().get(0).peso());
        assertEquals(List.of("TTF"), i.formatos());
        assertValor("40", i.subtotal());
        assertValor("45", c.resumen().productos());
        assertValor("30", c.resumen().licencias());
        assertValor("75", c.resumen().total());
        assertEquals(1, c.resumen().fuentes());
    }

    // RF-12 · RN-3 y RN-4
    @Test void repetirUnPesoOCambiarSuLicenciaNoAfectaALosDemas() {
        pesos(PERSONAL, 11, 12);
        var c = pesos(COMERCIAL, 11, 11);
        assertEquals(2, c.items().size());
        assertEquals(List.of(COMERCIAL, PERSONAL), c.items().stream().map(CarritoResponse.Item::licenciaId).toList());
        c = service.cambiarLicencia("ana", c.items().get(1).id(), WEB);
        assertEquals(List.of(COMERCIAL, WEB), c.items().stream().map(CarritoResponse.Item::licenciaId).toList());
        assertValor("68", c.resumen().total());
    }

    // RF-13 · RN-5, y el caso del diseño: 50 + 15
    @Test void laFamiliaReemplazaLosPesosYCobraUnaSolaLicencia() {
        pesos(PERSONAL, 10, 11);
        var c = familia(COMERCIAL);
        assertEquals(1, c.items().size());
        var i = c.items().get(0);
        assertEquals(Tipo.FAMILIA, i.tipo());
        assertEquals(3, i.pesos().size());
        assertValor("75", i.precioAnterior());
        assertEquals(33, i.porcentajeAhorro());
        assertValor("25", c.resumen().ahorro());
        assertValor("65", c.resumen().total());
        assertTrue(c.sugerencias().isEmpty());
        assertError(409, () -> pesos(PERSONAL, 10));
        assertEquals(1, familia(WEB).items().size());
    }

    // RN-12 · Uno por uno, con la licencia de mayor precio
    @Test void completarTodosLosPesosLosConvierteEnFamilia() {
        pesos(PERSONAL, 10);
        assertEquals(2, pesos(COMERCIAL, 11).items().size());
        var c = pesos(WEB, 12);
        assertEquals(1, c.items().size());
        assertEquals(Tipo.FAMILIA, c.items().get(0).tipo());
        assertEquals(COMERCIAL, c.items().get(0).licenciaId());
        assertValor("65", c.resumen().total());
    }

    // RN-12 · Nunca se cobra más por completar la familia
    @Test void siLaFamiliaCuestaMasLosPesosSiguenSueltos() {
        when(londrina.getPrecioFamilia()).thenReturn(new BigDecimal("80"));
        var c = pesos(PERSONAL, 10, 11, 12);
        assertEquals(3, c.items().size());
        assertValor("75", c.resumen().total());
        when(londrina.getPrecioFamilia()).thenReturn(null);
        assertEquals(3, pesos(PERSONAL, 10).items().size());
    }

    // RF-14 · RN-6: solo cuentan los precios, no las licencias
    @Test void noSugiereLaFamiliaSiLosPesosCuestanMenos() {
        assertTrue(pesos(COMERCIAL, 11, 12).sugerencias().isEmpty());
    }

    // RF-14 · RN-6 (igual) y RN-7
    @Test void sugiereLaFamiliaConLaLicenciaMasCompletaYElAhorroReal() {
        when(londrina.getPrecioFamilia()).thenReturn(new BigDecimal("55"));
        pesos(COMERCIAL, 10);
        var s = pesos(WEB, 11).sugerencias().get(0);
        assertEquals(2, s.pesosElegidos());
        assertEquals(3, s.pesosFamilia());
        assertEquals(COMERCIAL, s.licenciaId());
        assertValor("78", s.totalPesos());
        assertValor("70", s.totalFamilia());
        assertValor("8", s.ahorro());
    }

    // Fuentes gratuitas RN-2, RN-3 y RN-7
    @Test void enUnaFuenteGratuitaSoloSeCobraLaLicencia() {
        pesos(PERSONAL, 10);
        when(londrina.isGratuita()).thenReturn(true);
        var c = service.ver("ana");
        assertValor("0", c.resumen().total());
        assertNull(c.items().get(0).aviso());
        c = pesos(COMERCIAL, 11);
        assertValor("0", c.resumen().productos());
        assertValor("15", c.resumen().total());
    }

    // Fuentes gratuitas RN-4 y RN-9: sin precios guardados y una sola licencia por la familia
    @Test void laFamiliaGratuitaNoNecesitaPrecioYCobraUnaLicencia() {
        when(londrina.isGratuita()).thenReturn(true);
        when(londrina.getPrecioFamilia()).thenReturn(null);
        for (Variante v : List.of(outline, shadow, sketch)) v.setPrecio(null);
        var s = pesos(COMERCIAL, 10, 11).sugerencias().get(0);
        assertValor("30", s.totalPesos());
        assertValor("15", s.totalFamilia());
        var c = pesos(COMERCIAL, 12);
        assertEquals(Tipo.FAMILIA, c.items().get(0).tipo());
        assertValor("15", c.resumen().total());
        assertValor("0", service.cambiarLicencia("ana", c.items().get(0).id(), PERSONAL).resumen().total());
    }

    // Fuentes gratuitas RN-6
    @Test void unPesoSinPrecioNoSeRegalaSiLaFuenteEsDePago() {
        pesos(PERSONAL, 11);
        shadow.setPrecio(null);
        assertEquals(CarritoService.NO_DISPONIBLE, service.ver("ana").items().get(0).aviso());
        assertError(400, () -> pesos(PERSONAL, 11));
    }

    // RF-15 · RN-8
    @Test void elTotalUsaLosPreciosVigentes() {
        pesos(COMERCIAL, 11);
        shadow.setPrecio(new BigDecimal("27.50"));
        activas.get(1).setPrecioExtra(new BigDecimal("20"));
        assertValor("47.50", service.ver("ana").resumen().total());
    }

    // RN-9
    @Test void loQueYaNoSeVendeAvisaYNoSuma() {
        pesos(PERSONAL, 11, 12);
        enVenta(outline, sketch);
        var c = service.ver("ana");
        assertEquals(CarritoService.NO_DISPONIBLE, c.items().get(0).aviso());
        assertNull(c.items().get(1).aviso());
        assertValor("20", c.resumen().total());
        when(londrina.getEstado()).thenReturn(Tipografia.Estado.OCULTA);
        assertValor("0", service.ver("ana").resumen().total());
        assertEquals(2, service.ver("ana").items().size());
    }

    // RN-9
    @Test void unaLicenciaDesactivadaPideElegirOtra() {
        var id = pesos(COMERCIAL, 11).items().get(0).id();
        activas.remove(1);
        var c = service.ver("ana");
        assertEquals(CarritoService.LICENCIA_INACTIVA, c.items().get(0).aviso());
        assertValor("0", c.resumen().total());
        assertError(400, () -> service.cambiarLicencia("ana", id, COMERCIAL));
        assertValor("25", service.cambiarLicencia("ana", id, PERSONAL).resumen().total());
    }

    // RN-9
    @Test void laFamiliaSinOfertaYaNoSeCobra() {
        familia(PERSONAL);
        when(londrina.getPrecioFamilia()).thenReturn(null);
        assertEquals(CarritoService.NO_DISPONIBLE, service.ver("ana").items().get(0).aviso());
        assertError(400, () -> familia(PERSONAL));
    }

    // RN-2
    @Test void rechazaLoQueNoSeVende() {
        assertError(400, () -> pesos(PERSONAL, 99));
        assertError(400, () -> pesos(77, 11));
        assertError(400, () -> service.agregar("ana", new CarritoItemRequest(1L, PERSONAL, List.of(), false)));
        assertError(400, () -> service.agregar("ana", new CarritoItemRequest(1L, PERSONAL, List.of(11L), true)));
        assertError(404, () -> service.agregar("ana", new CarritoItemRequest(5L, PERSONAL, List.of(11L), false)));
        when(londrina.getEstado()).thenReturn(Tipografia.Estado.OCULTA);
        assertError(404, () -> pesos(PERSONAL, 11));
        assertTrue(guardados.isEmpty());
    }

    // RN-1
    @Test void nadieVeNiCambiaElCarritoDeOtro() {
        var id = pesos(PERSONAL, 11).items().get(0).id();
        assertTrue(service.ver("luis").items().isEmpty());
        assertError(404, () -> service.quitar("luis", id));
        assertError(404, () -> service.cambiarLicencia("luis", id, COMERCIAL));
        assertTrue(service.quitar("ana", id).items().isEmpty());
    }

    private CarritoResponse pesos(long licencia, long... ids) {
        return service.agregar("ana", new CarritoItemRequest(1L, licencia, Arrays.stream(ids).boxed().toList(), false));
    }

    private CarritoResponse familia(long licencia) { return service.agregar("ana", new CarritoItemRequest(1L, licencia, null, true)); }

    private void enVenta(Variante... vs) {
        when(variantes.findCatalogoDetailByTipografiaId(1L)).thenReturn(List.of(vs));
        when(archivos.findAllByVariante_VarianteIdInAndEstado(any(), eq(FontFile.Estado.DISPONIBLE))).thenReturn(Arrays.stream(vs).map(v -> {
            FontFile f = new FontFile();
            f.setVariante(v);
            f.setFormato(FontFile.Formato.TTF);
            return f;
        }).toList());
    }

    private static void assertValor(String esperado, BigDecimal real) { assertEquals(0, new BigDecimal(esperado).compareTo(real), () -> "era " + real); }

    private static void assertError(int status, Runnable accion) {
        assertEquals(status, assertThrows(ResponseStatusException.class, accion::run).getStatusCode().value());
    }

    private static Usuario usuario(long id) { Usuario u = mock(Usuario.class); when(u.getUsuarioId()).thenReturn(id); return u; }

    private static Licencia licencia(long id, Licencia.Tipo tipo, String extra) {
        Licencia l = new Licencia();
        l.setLicenciaId(id); l.setTipo(tipo); l.setDescripcion("Uso " + tipo); l.setPrecioExtra(new BigDecimal(extra));
        return l;
    }

    private static Variante variante(long id, int grosor, String precio) {
        Peso peso = mock(Peso.class);
        when(peso.getGrosor()).thenReturn((short) grosor);
        when(peso.getNombre()).thenReturn("Peso " + grosor);
        Variante v = new Variante();
        v.setVarianteId(id); v.setPeso(peso); v.setPrecio(new BigDecimal(precio));
        return v;
    }
}
