package com.miproyecto.backend.compra.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.carrito.dto.CarritoResponse;
import com.miproyecto.backend.carrito.repository.CarritoItemRepository;
import com.miproyecto.backend.carrito.service.CarritoService;
import com.miproyecto.backend.compra.model.Compra;
import com.miproyecto.backend.compra.model.CompraEvento.Origen;
import com.miproyecto.backend.compra.repository.*;
import com.miproyecto.backend.compra.wompi.Transaccion;
import com.miproyecto.backend.compra.wompi.WompiClient;
import com.miproyecto.backend.licencia.repository.LicenciaRepository;
import com.miproyecto.backend.tipografia.repository.*;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;

/** RF-17 (docs/auditorias/RF-17-estado-compra.md) · Si un paso falla, se deshace todo: usa las transacciones reales de Spring. */
class CompraAtomicidadTest {
    private final PlatformTransactionManager transacciones = mock(PlatformTransactionManager.class);
    private final CompraRepository compras = mock(CompraRepository.class);
    private final DetalleCompraRepository detalles = mock(DetalleCompraRepository.class);
    private final CompraEventoRepository eventos = mock(CompraEventoRepository.class);
    private final CarritoService carrito = mock(CarritoService.class);
    private final CarritoItemRepository items = mock(CarritoItemRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private CompraService service;

    @BeforeEach void setup() {
        when(transacciones.getTransaction(any())).thenAnswer(x -> new SimpleTransactionStatus(true));
        when(usuarios.findForUpdateByUsername("ana")).thenReturn(Optional.of(mock(Usuario.class)));
        BigDecimal veinte = new BigDecimal("20");
        when(carrito.ver("ana")).thenReturn(new CarritoResponse(List.of(new CarritoResponse.Item(1L, CarritoResponse.Tipo.FAMILIA, 1L, "x", "x", "x",
                List.of(), List.of(), 1L, veinte, null, 0, BigDecimal.ZERO, veinte, BigDecimal.ZERO, null)), List.of(),
                new CarritoResponse.Resumen(1, veinte, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, veinte), List.of(), null));
        ProxyFactory f = new ProxyFactory(new CompraService(compras, detalles, eventos, carrito, items, usuarios,
                mock(TipografiaRepository.class), mock(VarianteRepository.class), mock(LicenciaRepository.class), mock(WompiClient.class),
                mock(com.miproyecto.backend.cupon.service.CuponService.class)));
        f.setProxyTargetClass(true);
        f.addAdvice(new TransactionInterceptor(transacciones, new AnnotationTransactionAttributeSource()));
        service = (CompraService) f.getProxy();
    }

    @Test void laOrdenNoSeGuardaSinSuDetalle() {
        when(detalles.saveAll(any())).thenThrow(new DataIntegrityViolationException("ck_dc_subtotal"));
        assertThrows(DataIntegrityViolationException.class, () -> service.crear("ana", new BigDecimal("20")));
        verify(compras).save(any());
        verify(transacciones).rollback(any());
        verify(transacciones, never()).commit(any());
    }

    @Test void niLaOrdenNiElPagoSeGuardanSinSuHistorial() {
        when(eventos.save(any())).thenThrow(new DataIntegrityViolationException("compra_evento"));
        assertThrows(DataIntegrityViolationException.class, () -> service.crear("ana", new BigDecimal("20")));
        Compra compra = new Compra();
        compra.setTotal(new BigDecimal("20"));
        when(compras.usernameDeReferencia("TTS-1")).thenReturn(Optional.of("ana"));
        when(compras.findByReferenciaPago("TTS-1")).thenReturn(Optional.of(compra));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.aplicar(new Transaccion("t-1", "APPROVED", "TTS-1", 2000L, "COP", "CARD"), Origen.WEBHOOK));
        verify(transacciones, times(2)).rollback(any());
        verify(transacciones, never()).commit(any());
    }

    @Test void elPagoNoSeRegistraSiFallaLaActualizacionDelCarrito() {
        Compra compra = new Compra();
        compra.setTotal(new BigDecimal("20"));
        when(compras.usernameDeReferencia("TTS-1")).thenReturn(Optional.of("ana"));
        when(compras.findByReferenciaPago("TTS-1")).thenReturn(Optional.of(compra));
        doThrow(new DataIntegrityViolationException("x")).when(items).deleteAll(any());
        Transaccion pago = new Transaccion("t-1", "APPROVED", "TTS-1", 2000L, "COP", "CARD");
        assertThrows(DataIntegrityViolationException.class, () -> service.aplicar(pago, Origen.WEBHOOK)); // el webhook responde con error y Wompi reintenta
        verify(transacciones).rollback(any());
        verify(transacciones, never()).commit(any());
        doNothing().when(items).deleteAll(any());
        compra.setEstado(Compra.Estado.PENDIENTE);
        compra.setTransaccionId(null);
        service.aplicar(pago, Origen.WEBHOOK);
        verify(transacciones, times(1)).commit(any());
    }
}
