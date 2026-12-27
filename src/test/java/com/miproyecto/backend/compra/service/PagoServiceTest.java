package com.miproyecto.backend.compra.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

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
        verify(compras).aplicar(real);
    }

    // RN-7 y RN-13
    @Test void alVolverSeConsultaYSeDevuelveSoloLaCompraPropia() {
        when(wompi.consultar("t-1")).thenReturn(Optional.of(real));
        service.confirmar("ana", "t-1");
        var orden = inOrder(compras);
        orden.verify(compras).aplicar(real);
        orden.verify(compras).verPorReferencia("ana", "TTS-1");
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.confirmar("ana", "nada")).getStatusCode().value());
    }

    // RN-11
    @Test void antesDeCrearActualizaLosPagosEnProceso() {
        when(compras.transaccionesEnProceso("ana")).thenReturn(List.of("t-1"));
        when(wompi.consultar("t-1")).thenReturn(Optional.of(real));
        service.iniciar("ana", BigDecimal.TEN);
        var orden = inOrder(compras);
        orden.verify(compras).aplicar(real);
        orden.verify(compras).crear("ana", BigDecimal.TEN);
    }
}
