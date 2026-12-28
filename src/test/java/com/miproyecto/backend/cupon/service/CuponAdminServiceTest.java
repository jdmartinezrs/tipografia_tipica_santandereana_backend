package com.miproyecto.backend.cupon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.compra.repository.CompraRepository;
import com.miproyecto.backend.cupon.dto.CuponDtos.*;
import com.miproyecto.backend.cupon.model.Cupon;
import com.miproyecto.backend.cupon.repository.CuponRepository;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** RF-19 RN-13 (docs/specs/RF-19-cupones.md). */
class CuponAdminServiceTest {
    private static final LocalDate HOY = LocalDate.now(CuponService.COLOMBIA);
    private final CuponRepository cupones = mock(CuponRepository.class);
    private final CompraRepository compras = mock(CompraRepository.class);
    private final TipografiaRepository tipografias = mock(TipografiaRepository.class);
    private final CuponAdminService service = new CuponAdminService(cupones, compras, tipografias);

    @BeforeEach void setup() {
        Tipografia londrina = mock(Tipografia.class);
        when(londrina.getTipografiaId()).thenReturn(1L);
        when(londrina.getNombre()).thenReturn("Londrina");
        when(tipografias.findAllById(any())).thenAnswer(x -> ((Collection<?>) x.getArgument(0)).contains(1L) ? List.of(londrina) : List.of());
        when(cupones.saveAndFlush(any())).thenAnswer(x -> { Cupon c = x.getArgument(0); ReflectionTestUtils.setField(c, "cuponId", 7L); return c; });
    }

    @Test void creaElCuponEnMayusculas() {
        Detalle d = service.crear(datos(" promo-20 ", Cupon.Tipo.PORCENTAJE, "20", HOY, null, List.of(1L)));
        assertEquals("PROMO-20", d.codigo());
        assertEquals(Situacion.ACTIVO, d.situacion());
        assertEquals(List.of(new Fuente(1L, "Londrina")), d.tipografias());
    }

    @Test void rechazaDatosIncoherentes() {
        assertError(400, () -> service.crear(datos("A-1", Cupon.Tipo.PORCENTAJE, "101", HOY, null, null)));
        assertError(400, () -> service.crear(datos("A-1", Cupon.Tipo.FIJO, "10.5", HOY, null, null)));
        assertError(400, () -> service.crear(datos("A-1", Cupon.Tipo.FIJO, "10", HOY, HOY.minusDays(1), null)));
        assertError(400, () -> service.crear(datos("A-1", Cupon.Tipo.FIJO, "10", HOY, null, List.of(1L, 9L))));
        when(cupones.existsByCodigo("A-1")).thenReturn(true);
        assertError(409, () -> service.crear(datos("a-1", Cupon.Tipo.FIJO, "10.00", HOY, null, null)));
        verify(cupones, never()).saveAndFlush(any());
    }

    @Test void editaTodoMenosElCodigo() {
        Cupon c = guardado("PROMO");
        assertError(400, () -> service.editar(7L, datos("OTRO", Cupon.Tipo.FIJO, "10", HOY, null, null)));
        service.editar(7L, datos("promo", Cupon.Tipo.FIJO, "3000", HOY, null, List.of(1L)));
        assertEquals(new BigDecimal("3000"), c.getValor());
        assertEquals(Set.of(1L), c.getTipografiaIds());
        assertFalse(service.cambiarEstado(7L, false).activo());
        assertError(404, () -> service.cambiarEstado(8L, true));
    }

    @Test void listaConUsosYSituacion() {
        Cupon c = guardado("PROMO");
        c.definir(Cupon.Tipo.FIJO, BigDecimal.TEN, HOY, null, 2, null, Set.of());
        when(cupones.findAllByCodigoContainingOrderByCuponIdDesc(eq("PRO"), any())).thenReturn(new PageImpl<>(List.of(c)));
        when(compras.usosPagados(List.of(7L))).thenReturn(List.<Object[]>of(new Object[] {7L, 2L}));
        Detalle d = service.listar(" pro", 0, 10).items().get(0);
        assertEquals(2, d.usos());
        assertEquals(Situacion.AGOTADO, d.situacion());
        c.definir(Cupon.Tipo.FIJO, BigDecimal.TEN, HOY.plusDays(1), null, null, null, Set.of());
        assertEquals(Situacion.PROGRAMADO, service.cambiarEstado(7L, true).situacion());
        c.definir(Cupon.Tipo.FIJO, BigDecimal.TEN, HOY.minusDays(3), HOY.minusDays(1), null, null, Set.of());
        assertEquals(Situacion.VENCIDO, service.cambiarEstado(7L, true).situacion());
    }

    private Cupon guardado(String codigo) {
        Cupon c = new Cupon(codigo);
        ReflectionTestUtils.setField(c, "cuponId", 7L);
        c.definir(Cupon.Tipo.FIJO, BigDecimal.TEN, HOY, null, null, null, Set.of());
        when(cupones.bloquear(7L)).thenReturn(Optional.of(c));
        return c;
    }
    private static Guardar datos(String codigo, Cupon.Tipo tipo, String valor, LocalDate inicio, LocalDate fin, List<Long> fuentes) {
        return new Guardar(codigo, tipo, new BigDecimal(valor), inicio, fin, null, null, fuentes);
    }
    private static void assertError(int status, org.junit.jupiter.api.function.Executable accion) {
        assertEquals(status, assertThrows(ResponseStatusException.class, accion).getStatusCode().value());
    }
}
