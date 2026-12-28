package com.miproyecto.backend.cupon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.carrito.dto.CarritoResponse.Item;
import com.miproyecto.backend.carrito.dto.CarritoResponse.Tipo;
import com.miproyecto.backend.compra.model.Compra.Estado;
import com.miproyecto.backend.compra.repository.CompraRepository;
import com.miproyecto.backend.cupon.model.CarritoCupon;
import com.miproyecto.backend.cupon.model.Cupon;
import com.miproyecto.backend.cupon.repository.CarritoCuponRepository;
import com.miproyecto.backend.cupon.repository.CuponRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** RF-19 (docs/specs/RF-19-cupones.md). Carrito: fuente 1 por 10.000 y fuente 2 por 5.555. */
class CuponServiceTest {
    private static final LocalDate HOY = LocalDate.now(CuponService.COLOMBIA);
    private final CuponRepository cupones = mock(CuponRepository.class);
    private final CarritoCuponRepository puestos = mock(CarritoCuponRepository.class);
    private final CompraRepository compras = mock(CompraRepository.class);
    private final CuponService service = new CuponService(cupones, puestos, compras);
    private final List<Item> carrito = List.of(item(100, 1, "10000"), item(101, 2, "5555"));

    // RN-1 y RN-2
    @Test void calculaPorcentajeYValorFijo() {
        assertDescuentos(cupon(Cupon.Tipo.PORCENTAJE, "20"), "2000.00", "1111.00");
        assertDescuentos(cupon(Cupon.Tipo.PORCENTAJE, "20", 2), null, "1111.00");
        assertDescuentos(cupon(Cupon.Tipo.PORCENTAJE, "15", 2), null, "833.00");                      // 833,25 a pesos enteros
        assertDescuentos(cupon(Cupon.Tipo.PORCENTAJE, "100"), "10000.00", "5555.00");
        assertDescuentos(cupon(Cupon.Tipo.FIJO, "8000", 2), null, "5555.00");                         // nunca más que el producto
        Map<Long, BigDecimal> fijo = CuponService.repartir(cupon(Cupon.Tipo.FIJO, "1000"), carrito);
        assertEquals(new BigDecimal("1000.00"), fijo.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    // RN-4
    @Test void validaVigenciaLimitesYProductos() {
        assertRechazo("Este cupón aún no está vigente.", vigencia(HOY.plusDays(1), null));
        assertRechazo("Este cupón ya venció.", vigencia(HOY.minusDays(5), HOY.minusDays(1)));
        assertRechazo("Este cupón no aplica a los productos de tu carrito.", cupon(Cupon.Tipo.FIJO, "1000", 9));
        service.aplicar(1L, "promo", registrar(vigencia(HOY, HOY)));                                  // ambos días incluidos

        Cupon limitado = vigencia(HOY, null);
        limitado.definir(Cupon.Tipo.FIJO, BigDecimal.TEN, HOY, null, 3, 1, Set.of());
        when(compras.usosDelCupon(7L, 1L)).thenReturn(3L);
        assertRechazo("Este cupón ya alcanzó su límite de usos.", limitado);
        when(compras.countByCuponIdAndUsuario_UsuarioIdAndEstado(7L, 1L, Estado.PAGADA)).thenReturn(1L);
        assertRechazo("Ya usaste este cupón.", limitado);
        verify(puestos, times(1)).save(any());
    }

    // RN-3 · Se aceptan minúsculas y espacios
    @Test void normalizaElCodigo() {
        service.aplicar(1L, "  promo ", registrar(cupon(Cupon.Tipo.FIJO, "1000")));
        verify(puestos).save(argThat(p -> p.getUsuarioId() == 1L && p.getCuponId() == 7L));
    }

    // RN-9
    @Test void noRevelaCodigosYFrenaLosIntentos() {
        Cupon inactivo = cupon(Cupon.Tipo.FIJO, "1000");
        inactivo.setActivo(false);
        registrar(inactivo);
        assertEquals(mensaje(404, "PROMO"), mensaje(404, "NO-EXISTE"));
        for (int i = 2; i < CuponService.MAX_FALLOS; i++) mensaje(404, "NO-EXISTE");
        inactivo.setActivo(true);
        mensaje(429, "PROMO");
        service.aplicar(2L, "PROMO", carrito);                                                         // el freno es por cliente
    }

    // RN-5
    @Test void siDejaDeServirAvisaYNoDescuenta() {
        assertTrue(service.delCarrito(1L, carrito).isEmpty());
        Cupon c = cupon(Cupon.Tipo.PORCENTAJE, "12.50");
        when(puestos.findById(1L)).thenReturn(Optional.of(new CarritoCupon(1L, 7L)));
        when(cupones.findById(7L)).thenReturn(Optional.of(c));
        var r = service.delCarrito(1L, carrito).orElseThrow();
        assertNull(r.cupon().aviso());
        assertEquals("12,5 % de descuento en todo el carrito", r.cupon().descripcion());
        assertEquals(2, r.descuentos().size());
        c.setActivo(false);
        r = service.delCarrito(1L, carrito).orElseThrow();
        assertEquals("Este cupón ya no está disponible.", r.cupon().aviso());
        assertTrue(r.descuentos().isEmpty());
        c.setActivo(true);
        c.definir(Cupon.Tipo.FIJO, new BigDecimal("5000.00"), HOY, null, null, null, Set.of(2L));
        assertEquals("$5.000 de descuento en Fuente 2", service.delCarrito(1L, carrito).orElseThrow().cupon().descripcion());
    }

    // RN-10
    @Test void alPagarSoloSaleElCuponUsado() {
        CarritoCupon puesto = new CarritoCupon(1L, 7L);
        when(puestos.findById(1L)).thenReturn(Optional.of(puesto));
        service.usado(1L, null);
        service.usado(1L, 8L);
        verify(puestos, never()).delete(any());
        service.usado(1L, 7L);
        verify(puestos).delete(puesto);
    }

    private void assertDescuentos(Cupon c, String primero, String segundo) {
        Map<Long, BigDecimal> d = CuponService.repartir(c, carrito);
        assertEquals(primero == null ? null : new BigDecimal(primero), d.get(100L));
        assertEquals(new BigDecimal(segundo), d.get(101L));
    }
    private void assertRechazo(String mensaje, Cupon c) { registrar(c); assertEquals(mensaje, mensaje(409, "PROMO")); }
    private String mensaje(int status, String codigo) {
        var ex = assertThrows(ResponseStatusException.class, () -> service.aplicar(1L, codigo, carrito));
        assertEquals(status, ex.getStatusCode().value());
        return ex.getReason();
    }
    private List<Item> registrar(Cupon c) { when(cupones.findByCodigo("PROMO")).thenReturn(Optional.of(c)); return carrito; }
    private static Cupon vigencia(LocalDate inicio, LocalDate fin) {
        Cupon c = cupon(Cupon.Tipo.FIJO, "10");
        c.definir(Cupon.Tipo.FIJO, BigDecimal.TEN, inicio, fin, null, null, Set.of());
        return c;
    }
    private static Cupon cupon(Cupon.Tipo tipo, String valor, long... fuentes) {
        Cupon c = new Cupon("PROMO");
        ReflectionTestUtils.setField(c, "cuponId", 7L);
        c.definir(tipo, new BigDecimal(valor), HOY, null, null, null, new HashSet<>(Arrays.stream(fuentes).boxed().toList()));
        return c;
    }
    private static Item item(long id, long fuente, String subtotal) {
        BigDecimal s = new BigDecimal(subtotal);
        return new Item(id, Tipo.FAMILIA, fuente, "Fuente " + fuente, "x", "x", List.of(), List.of(), 1L, s, null, 0, BigDecimal.ZERO, s, BigDecimal.ZERO, null);
    }
}
