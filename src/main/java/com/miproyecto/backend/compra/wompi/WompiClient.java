package com.miproyecto.backend.compra.wompi;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.JsonNode;

/** RF-16 · Wompi: dirección de pago firmada, firma de los eventos y consulta de transacciones. Las claves solo viven en el backend. */
@Component
public class WompiClient {
    static final String CHECKOUT = "https://checkout.wompi.co/p/";
    static final String MONEDA = "COP";
    private static final String SIN_CONSULTA = "No pudimos consultar el pago. Inténtalo de nuevo en unos minutos.";
    private static final Logger log = LoggerFactory.getLogger(WompiClient.class);
    private final RestClient client;
    private final String publicKey, integritySecret, eventsSecret, urlRegreso;
    private final boolean configurado;

    @Autowired
    public WompiClient(RestClient.Builder builder, @Value("${app.wompi.public-key:}") String publicKey,
            @Value("${app.wompi.private-key:}") String privateKey, @Value("${app.wompi.integrity-secret:}") String integritySecret,
            @Value("${app.wompi.events-secret:}") String eventsSecret, @Value("${app.frontend.url}") String frontend,
            @Value("${server.port:8080}") int puerto) {
        this(builder.requestFactory(conTiempoLimite()), publicKey, privateKey, integritySecret, eventsSecret, urlRegreso(frontend, puerto));
    }

    /** Para pruebas: usa el builder tal cual (p. ej. enlazado a MockRestServiceServer). */
    WompiClient(RestClient.Builder builder, String publicKey, String privateKey, String integritySecret, String eventsSecret,
            String urlRegreso) {
        this.publicKey = publicKey.trim(); this.integritySecret = integritySecret.trim(); this.eventsSecret = eventsSecret.trim();
        this.urlRegreso = urlRegreso;
        this.configurado = Stream.of(publicKey, privateKey, integritySecret, eventsSecret).noneMatch(String::isBlank);
        boolean produccion = this.publicKey.startsWith("pub_prod_");
        if (!configurado) log.warn("Faltan claves de Wompi: los pagos responderán 503");
        else exigirMismoAmbiente(produccion ? "prod" : "test", privateKey.trim());
        this.client = builder.baseUrl(produccion ? "https://production.wompi.co/v1" : "https://sandbox.wompi.co/v1")
                .defaultHeader("Authorization", "Bearer " + privateKey.trim()).build();
    }

    /**
     * Wompi responde 403 si la dirección de regreso es localhost. En desarrollo se usa localtest.me, un dominio público
     * que apunta a 127.0.0.1: el navegador vuelve a este backend y {@code /regreso} lo lleva a la tienda en localhost.
     */
    static String urlRegreso(String frontend, int puerto) {
        String host = java.net.URI.create(frontend).getHost();
        return "localhost".equals(host) || "127.0.0.1".equals(host) ? "http://localtest.me:" + puerto + "/api/pagos/wompi/regreso"
                : resultado(frontend);
    }

    /** Página de la tienda que muestra el resultado del pago. */
    public static String resultado(String frontend) { return frontend.replaceAll("/+$", "") + "/carrito/resultado"; }

    /** Mezclar claves de prueba y de producción haría fallar los pagos sin una causa visible. */
    private void exigirMismoAmbiente(String ambiente, String privateKey) {
        if (!publicKey.startsWith("pub_" + ambiente + "_") || !privateKey.startsWith("prv_" + ambiente + "_")
                || !integritySecret.startsWith(ambiente + "_integrity_") || !eventsSecret.startsWith(ambiente + "_events_"))
            throw new IllegalStateException("Las claves de Wompi no son del mismo ambiente (prueba o producción) o están en la propiedad equivocada");
    }

    private static SimpleClientHttpRequestFactory conTiempoLimite() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5000); f.setReadTimeout(5000);
        return f;
    }

    /** RN-5 · La firma cubre referencia, importe, moneda y vencimiento. */
    public String urlPago(String referencia, BigDecimal total, Instant vence) {
        exigirClaves();
        long centavos = centavos(total);
        String expira = vence.truncatedTo(ChronoUnit.SECONDS).toString().replace("Z", ".000Z");
        Map<String, String> p = new LinkedHashMap<>();
        p.put("public-key", publicKey);
        p.put("currency", MONEDA);
        p.put("amount-in-cents", String.valueOf(centavos));
        p.put("reference", referencia);
        p.put("signature:integrity", sha256(referencia + centavos + MONEDA + expira + integritySecret));
        p.put("redirect-url", urlRegreso);
        p.put("expiration-time", expira);
        return p.entrySet().stream().map(e -> UriUtils.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                + UriUtils.encode(e.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&", CHECKOUT + "?", ""));
    }

    /** RN-6 · SHA-256 de los valores que indica el propio evento + timestamp + secreto. */
    public boolean firmaValida(JsonNode evento) {
        exigirClaves();
        JsonNode propiedades = evento.path("signature").path("properties");
        if (!propiedades.isArray() || propiedades.isEmpty()) return false;
        StringBuilder texto = new StringBuilder();
        for (JsonNode propiedad : propiedades) {
            JsonNode valor = evento.path("data");
            for (String parte : propiedad.asString("").split("\\.")) valor = valor.path(parte);
            texto.append(valor.asString(""));
        }
        texto.append(evento.path("timestamp").asString("")).append(eventsSecret);
        String recibida = evento.path("signature").path("checksum").asString("").toLowerCase(java.util.Locale.ROOT);
        return MessageDigest.isEqual(sha256(texto.toString()).getBytes(StandardCharsets.UTF_8), recibida.getBytes(StandardCharsets.UTF_8));
    }

    @JsonIgnoreProperties(ignoreUnknown = true) record Respuesta(Transaccion data) {}

    /** RN-7 · Única fuente del resultado de un pago. Vacío si la transacción no existe. */
    public Optional<Transaccion> consultar(String transaccionId) {
        exigirClaves();
        try {
            Respuesta r = client.get().uri("/transactions/{id}", transaccionId).retrieve().body(Respuesta.class);
            return Optional.ofNullable(r).map(Respuesta::data);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (RestClientException ex) {
            log.error("No se pudo consultar la transacción en Wompi: {}", ex.getClass().getSimpleName()); // sin el cuerpo de la respuesta
            throw noDisponible(SIN_CONSULTA);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true) record Lista(List<Transaccion> data) {}

    /** RF-17 RN-6 · Todos los intentos de pago de una compra, aunque no haya llegado ningún aviso. */
    public List<Transaccion> buscarPorReferencia(String referencia) {
        exigirClaves();
        try {
            Lista r = client.get().uri("/transactions?reference={r}", referencia).retrieve().body(Lista.class);
            if (r == null || r.data() == null) throw noDisponible(SIN_CONSULTA);                    // no confundir con "sin pagos"
            return r.data().stream().filter(t -> referencia.equals(t.reference())).toList();
        } catch (RestClientException ex) {
            log.error("No se pudo buscar la compra en Wompi: {}", ex.getClass().getSimpleName());
            throw noDisponible(SIN_CONSULTA);
        }
    }

    public boolean configurado() { return configurado; }

    public static long centavos(BigDecimal total) { return total.movePointRight(2).longValueExact(); }

    private void exigirClaves() { if (!configurado) throw noDisponible("Los pagos en línea no están disponibles por ahora."); }

    private static ResponseStatusException noDisponible(String mensaje) { return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, mensaje); }

    static String sha256(String texto) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
