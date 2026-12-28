package com.miproyecto.backend.compra.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.compra.dto.CompraResponse;
import com.miproyecto.backend.compra.model.Compra;
import com.miproyecto.backend.compra.model.CompraEvento.Origen;
import com.miproyecto.backend.compra.service.CompraService.EnRevision;
import com.miproyecto.backend.compra.wompi.Transaccion;
import com.miproyecto.backend.compra.wompi.WompiClient;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class PagoServiceTest {
    private final CompraService compras = mock(CompraService.class);
    private final WompiClient wompi = mock(WompiClient.class);
    private final PagoService service = new PagoService(compras, wompi);
    private final Transaccion real = new Transaccion("t-1", "DECLINED", "TTS-1", 6550L, "COP", "CARD");
    private final Transaccion aprobada = new Transaccion("t-2", "APPROVED", "TTS-1", 6550L, "COP", "CARD");

    private static JsonNode evento(String tipo) {
        return JsonMapper.builder().build().readTree("{\"event\":\"" + tipo + "\",\"data\":{\"transaction\":{\"id\":\"t-1\",\"status\":\"APPROVED\",\"reference\":\"TTS-DE-OTRA-COMPRA\"}}}");
    }

    // RN-6
    @Test void unEventoSinFirmaValidaNoHaceNada() {
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> service.recibirEvento(evento("transaction.updated"))).getStatusCode().value());
        verify(wompi, never()).consultar(any());
        verifyNoInteractions(compras);
    }

    // RN-7: el estado y la referencia del cuerpo no se usan
    @Test void elResultadoSaleDeLaConsultaYNoDelEvento() {
        when(wompi.firmaValida(any())).thenReturn(true);
        when(wompi.consultar("t-1")).thenReturn(Optional.of(real));
        service.recibirEvento(evento("nequi_token.updated"));
        verifyNoInteractions(compras);
        service.recibirEvento(evento("transaction.updated"));
        verify(compras).aplicar(real, Origen.WEBHOOK);
    }

    // RN-7 y RN-13
    @Test void alVolverSeConsultaYSeDevuelveSoloLaCompraPropia() {
        when(wompi.consultar("t-1")).thenReturn(Optional.of(real));
        service.confirmar("ana", "t-1");
        var orden = inOrder(compras);
        orden.verify(compras).aplicar(real, Origen.REGRESO);
        orden.verify(compras).verPorReferencia("ana", "TTS-1");
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.confirmar("ana", "nada")).getStatusCode().value());
    }

    // RF-17 RN-6
    @Test void antesDeReemplazarUnaCompraBuscaSusPagos() {
        when(compras.pendientes("ana")).thenReturn(List.of(new EnRevision(5L, "TTS-1", null, false)));
        when(wompi.buscarPorReferencia("TTS-1")).thenReturn(List.of(aprobada, real));
        when(compras.ver("ana", 5L)).thenReturn(compra(Compra.Estado.FALLIDA));
        service.iniciar("ana", BigDecimal.TEN);
        var orden = inOrder(compras);
        orden.verify(compras).aplicar(real, Origen.REVISION);
        orden.verify(compras).aplicar(aprobada, Origen.REVISION);                          // la aprobada decide
        orden.verify(compras).crear("ana", BigDecimal.TEN);

        when(compras.ver("ana", 5L)).thenReturn(compra(Compra.Estado.PAGADA));
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.iniciar("ana", BigDecimal.TEN)).getStatusCode().value());
        verify(compras, times(1)).crear(any(), any());
    }

    // RF-17 RN-7 y RN-8
    @Test void laRevisionRecuperaPagosYCancelaLoVencido() {
        when(wompi.configurado()).thenReturn(true);
        when(compras.porRevisar()).thenReturn(List.of(new EnRevision(1L, "TTS-1", null, true), new EnRevision(2L, "TTS-2", null, true),
                new EnRevision(3L, "TTS-3", null, false), new EnRevision(4L, "TTS-4", "t-9", true)));
        when(wompi.buscarPorReferencia("TTS-1")).thenReturn(List.of(aprobada));
        when(wompi.consultar("t-9")).thenReturn(Optional.of(real));
        service.revisar();
        verify(compras).aplicar(aprobada, Origen.REVISION);
        verify(compras).cancelarSinPago("TTS-2");
        verify(compras).aplicar(real, Origen.REVISION);                                    // con transacción conocida se consulta por id
        verify(compras, times(1)).cancelarSinPago(any());
    }

    // RF-17 RN-9
    @Test void siWompiFallaNoSeCancelaNada() {
        service.revisar();                                                                 // sin claves
        verifyNoInteractions(compras);
        when(wompi.configurado()).thenReturn(true);
        when(compras.porRevisar()).thenReturn(List.of(new EnRevision(1L, "TTS-1", null, true), new EnRevision(2L, "TTS-2", null, true)));
        when(wompi.buscarPorReferencia(any())).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
        service.revisar();
        verify(wompi, times(1)).buscarPorReferencia(any());
        verify(compras, never()).cancelarSinPago(any());
    }

    // Una compra con problemas no impide revisar las demás
    @Test void unErrorEnUnaCompraNoDetieneLaRevision() {
        when(wompi.configurado()).thenReturn(true);
        when(compras.porRevisar()).thenReturn(List.of(new EnRevision(1L, "TTS-1", null, false), new EnRevision(2L, "TTS-2", null, true)));
        when(wompi.buscarPorReferencia("TTS-1")).thenReturn(List.of(aprobada));
        doThrow(new IllegalStateException()).when(compras).aplicar(any(), any());
        service.revisar();
        verify(compras).cancelarSinPago("TTS-2");
    }

    private static CompraResponse compra(Compra.Estado estado) {
        return new CompraResponse(5L, "TTS-1", estado, BigDecimal.TEN, null, null, List.of(), null, BigDecimal.ZERO, null);
    }
}
