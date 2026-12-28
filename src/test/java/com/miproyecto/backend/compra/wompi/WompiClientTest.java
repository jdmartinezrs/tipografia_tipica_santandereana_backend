package com.miproyecto.backend.compra.wompi;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;

/** RF-16 (docs/specs/RF-16-pagos.md). Las claves son inventadas. */
class WompiClientTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final WompiClient wompi = cliente("pub_test_a", "prv_test_b", "test_integrity_c", "test_events_d");

    private WompiClient cliente(String pub, String prv, String integridad, String eventos) {
        return new WompiClient(builder, pub, prv, integridad, eventos, WompiClient.urlRegreso("https://tienda.example/", 8080));
    }

    // CA-1 · RN-5
    @Test void laDireccionDePagoVaFirmadaYSinDatosPersonales() {
        String url = wompi.urlPago("TTS-1", new BigDecimal("65.50"), Instant.parse("2026-12-26T10:00:00.123456Z"));
        assertTrue(url.startsWith("https://checkout.wompi.co/p/?"));
        var p = UriComponentsBuilder.fromUriString(url).build().getQueryParams();
        assertEquals("6550", p.getFirst("amount-in-cents"));
        assertEquals("COP", p.getFirst("currency"));
        assertEquals("pub_test_a", p.getFirst("public-key"));
        assertEquals("https%3A%2F%2Ftienda.example%2Fcarrito%2Fresultado", p.getFirst("redirect-url"));
        assertEquals("2026-12-26T10%3A00%3A00.000Z", p.getFirst("expiration-time"));
        assertEquals(WompiClient.sha256("TTS-16550COP2026-12-26T10:00:00.000Ztest_integrity_c"), p.getFirst("signature%3Aintegrity"));
        assertEquals(7, p.size());
        for (String secreto : new String[] {"prv_test_b", "test_integrity_c", "test_events_d"}) assertFalse(url.contains(secreto));
    }

    // Wompi bloquea localhost con un 403
    @Test void enDesarrolloVuelvePorElBackend() {
        for (String local : new String[] {"http://localhost:4200", "http://127.0.0.1:4200/"})
            assertEquals("http://localtest.me:8080/api/pagos/wompi/regreso", WompiClient.urlRegreso(local, 8080));
        assertEquals("https://localhost.example/carrito/resultado", WompiClient.urlRegreso("https://localhost.example", 8080));
    }

    /** Ejemplo publicado en la documentación de Wompi. */
    @Test void laFirmaCoincideConElEjemploOficial() {
        assertEquals("37c8407747e595535433ef8f6a811d853cd943046624a0ec04662b17bbf33bf5",
                WompiClient.sha256("sk8-438k4-xmxm392-sn2m2490000COPprod_integrity_Z5mMke9x0k8gpErbDqwrJXMqsI6SFli6"));
    }

    // RN-6
    @Test void soloAceptaEventosConFirmaValida() {
        String firma = WompiClient.sha256("t-1APPROVED65501530291411test_events_d");
        String evento = """
                {"event":"transaction.updated","data":{"transaction":{"id":"t-1","status":"%s","amount_in_cents":6550,"reference":"TTS-1"}},
                 "signature":{"properties":["transaction.id","transaction.status","transaction.amount_in_cents"],"checksum":"%s"},"timestamp":1530291411}""";
        assertTrue(valida(evento.formatted("APPROVED", firma)));
        assertTrue(valida(evento.formatted("APPROVED", firma.toUpperCase())));
        assertFalse(valida(evento.formatted("DECLINED", firma)));
        assertFalse(valida(evento.formatted("APPROVED", "")));
        assertFalse(valida("{}"));
        // Sin propiedades firmadas la firma no diría nada del pago
        assertFalse(valida("{\"signature\":{\"properties\":[],\"checksum\":\"" + WompiClient.sha256("1test_events_d") + "\"},\"timestamp\":1}"));
    }

    private boolean valida(String json) { return wompi.firmaValida(JsonMapper.builder().build().readTree(json)); }

    // CA-2 · RN-1 y RN-7
    @Test void consultaConLaClavePrivadaYDescartaLosDatosDeLaTarjeta() {
        server.expect(requestTo("https://sandbox.wompi.co/v1/transactions/t-1")).andExpect(header("Authorization", "Bearer prv_test_b"))
                .andRespond(withSuccess("""
                        {"data":{"id":"t-1","status":"APPROVED","reference":"TTS-1","amount_in_cents":6550,"currency":"COP","payment_method_type":"CARD",
                         "payment_method":{"extra":{"last_four":"4242","brand":"VISA","card_holder":"ANA PEREZ"}}},"meta":{}}""", MediaType.APPLICATION_JSON));
        Transaccion t = wompi.consultar("t-1").orElseThrow();
        assertEquals(new Transaccion("t-1", "APPROVED", "TTS-1", 6550L, "COP", "CARD"), t);
        assertFalse(t.toString().contains("4242"));
        assertEquals(6, Arrays.stream(Transaccion.class.getRecordComponents()).count());
    }

    // RF-17 RN-6 y RN-9
    @Test void buscaPorReferenciaYNoConfundeUnaFallaConQueNoHayPagos() {
        String url = "https://sandbox.wompi.co/v1/transactions?reference=TTS-1";
        server.expect(requestTo(url)).andExpect(header("Authorization", "Bearer prv_test_b")).andRespond(withSuccess("""
                {"data":[{"id":"t-1","status":"DECLINED","reference":"TTS-1"},{"id":"t-2","status":"APPROVED","reference":"OTRA"}],"meta":{}}""", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withSuccess("{\"data\":[],\"meta\":{}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertEquals(java.util.List.of("t-1"), wompi.buscarPorReferencia("TTS-1").stream().map(Transaccion::id).toList());
        assertTrue(wompi.buscarPorReferencia("TTS-1").isEmpty());
        for (int i = 0; i < 2; i++)
            assertEquals(503, assertThrows(ResponseStatusException.class, () -> wompi.buscarPorReferencia("TTS-1")).getStatusCode().value());
    }

    // RN-14
    @Test void distingueUnaTransaccionInexistenteDeUnaFalla() {
        server.expect(requestTo("https://sandbox.wompi.co/v1/transactions/x")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("https://sandbox.wompi.co/v1/transactions/y")).andRespond(withServerError());
        assertEquals(Optional.empty(), wompi.consultar("x"));
        assertEquals(503, assertThrows(ResponseStatusException.class, () -> wompi.consultar("y")).getStatusCode().value());
    }

    // RN-14
    @Test void sinClavesResponde503YNoAceptaClavesMezcladas() {
        WompiClient sinClaves = cliente("", "", "", "");
        assertEquals(503, assertThrows(ResponseStatusException.class,
                () -> sinClaves.urlPago("r", BigDecimal.TEN, Instant.now())).getStatusCode().value());
        assertEquals(503, assertThrows(ResponseStatusException.class,
                () -> sinClaves.firmaValida(JsonMapper.builder().build().readTree("{}"))).getStatusCode().value());
        assertThrows(IllegalStateException.class, () -> cliente("pub_prod_a", "prv_test_b", "prod_integrity_c", "prod_events_d"));
        assertThrows(IllegalStateException.class, () -> cliente("prv_test_b", "pub_test_a", "test_integrity_c", "test_events_d"));
    }
}
