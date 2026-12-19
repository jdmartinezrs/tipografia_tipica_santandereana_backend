package com.miproyecto.backend.ubicacion.provider;

import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.*;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente de https://countrystatecity.in. La clave (CSC_API_KEY) solo vive en el backend.
 * Las listas se guardan en caché 24 h (ver spring.cache.*) para no gastar el cupo gratuito.
 */
@Component
public class CountryStateCityProvider implements UbicacionProvider {
    private static final Logger log = LoggerFactory.getLogger(CountryStateCityProvider.class);
    private static final Collator ES = Collator.getInstance(Locale.forLanguageTag("es"));
    private final RestClient client;
    private final boolean configurada;

    @Autowired
    public CountryStateCityProvider(RestClient.Builder builder,
            @Value("${app.ubicacion.csc.base-url:https://api.countrystatecity.in/v1}") String baseUrl,
            @Value("${app.ubicacion.csc.api-key:}") String apiKey) {
        this(builder.requestFactory(conTiempoLimite()), baseUrl, apiKey, true);
    }

    /** Para pruebas: usa el builder tal cual (p. ej. enlazado a MockRestServiceServer). */
    public CountryStateCityProvider(RestClient.Builder builder, String baseUrl, String apiKey, boolean configurado) {
        this.client = builder.baseUrl(baseUrl).defaultHeader("X-CSCAPI-KEY", apiKey).build();
        this.configurada = apiKey != null && !apiKey.isBlank();
        if (!configurada) log.warn("CSC_API_KEY no está configurada: los endpoints de ubicación responderán 503");
    }

    private static SimpleClientHttpRequestFactory conTiempoLimite() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5000); f.setReadTimeout(5000);
        return f;
    }

    @JsonIgnoreProperties(ignoreUnknown = true) record CscPais(String iso2, String name, String phonecode) {}
    @JsonIgnoreProperties(ignoreUnknown = true) record CscEstado(String iso2, String name) {}
    @JsonIgnoreProperties(ignoreUnknown = true) record CscCiudad(Long id, String name) {}

    @Override @Cacheable("ubicacion-paises")
    public List<PaisResponse> paises() {
        return obtener("/countries", new ParameterizedTypeReference<List<CscPais>>() {}).stream()
                .filter(p -> p.iso2() != null && p.name() != null)
                .map(p -> new PaisResponse(p.iso2().toUpperCase(Locale.ROOT), p.name(), indicativo(p.phonecode())))
                .sorted(Comparator.comparing(PaisResponse::nombre, ES)).toList();
    }

    @Override @Cacheable("ubicacion-departamentos")
    public List<DepartamentoResponse> departamentos(String paisIso2) {
        return obtener("/countries/{c}/states", new ParameterizedTypeReference<List<CscEstado>>() {}, paisIso2).stream()
                .filter(e -> e.iso2() != null && e.name() != null)
                .map(e -> new DepartamentoResponse(e.iso2().toUpperCase(Locale.ROOT), e.name()))
                .sorted(Comparator.comparing(DepartamentoResponse::nombre, ES)).toList();
    }

    @Override @Cacheable("ubicacion-ciudades")
    public List<CiudadResponse> ciudades(String paisIso2, String departamentoIso) {
        return obtener("/countries/{c}/states/{s}/cities", new ParameterizedTypeReference<List<CscCiudad>>() {}, paisIso2, departamentoIso).stream()
                .filter(c -> c.id() != null && c.name() != null)
                .map(c -> new CiudadResponse(c.id(), c.name()))
                .sorted(Comparator.comparing(CiudadResponse::nombre, ES)).toList();
    }

    private <T> List<T> obtener(String uri, ParameterizedTypeReference<List<T>> tipo, Object... variables) {
        if (!configurada) throw new UbicacionNoDisponibleException(null);
        try {
            List<T> body = client.get().uri(uri, variables).retrieve().body(tipo);
            return body == null ? List.of() : body.stream().filter(Objects::nonNull).toList();
        } catch (HttpClientErrorException.NotFound ex) {
            return List.of();                                   // país o departamento sin datos
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS) log.error("Cupo de CountryStateCity agotado");
            else log.error("CountryStateCity respondió {}", ex.getStatusCode());
            throw new UbicacionNoDisponibleException(ex);
        } catch (RestClientException ex) {
            log.error("No se pudo consultar CountryStateCity: {}", ex.getMessage());
            throw new UbicacionNoDisponibleException(ex);
        }
    }

    private static String indicativo(String phonecode) {
        if (phonecode == null || phonecode.isBlank()) return null;
        String limpio = phonecode.trim();
        return limpio.startsWith("+") ? limpio : "+" + limpio;
    }
}
