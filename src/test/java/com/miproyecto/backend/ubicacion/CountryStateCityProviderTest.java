package com.miproyecto.backend.ubicacion;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.miproyecto.backend.ubicacion.provider.CountryStateCityProvider;
import com.miproyecto.backend.ubicacion.provider.UbicacionNoDisponibleException;
import com.miproyecto.backend.ubicacion.provider.UbicacionProvider;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** RF-04 · CA-6: la clave va en la cabecera del backend, las respuestas se adaptan y se cachean. */
class CountryStateCityProviderTest {
    private static final String BASE = "https://csc.test/v1";

    private record Montaje(MockRestServiceServer server, CountryStateCityProvider provider) {}

    private static Montaje montar(String clave) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        return new Montaje(server, new CountryStateCityProvider(builder, BASE, clave, true));
    }

    @Test void paisesEnviaClaveYOrdenaConIndicativo() {
        Montaje m = montar("clave-secreta");
        m.server().expect(requestTo(BASE + "/countries")).andExpect(method(HttpMethod.GET))
                .andExpect(header("X-CSCAPI-KEY", "clave-secreta"))
                .andRespond(withSuccess("""
                        [{"id":48,"name":"Colombia","iso2":"CO","phonecode":"57","emoji":"x"},
                         {"id":10,"name":"Argentina","iso2":"AR","phonecode":"+54"},
                         {"id":66,"name":"Ecuador","iso2":"ec","phonecode":null}]""", MediaType.APPLICATION_JSON));
        var paises = m.provider().paises();
        assertEquals(3, paises.size());
        assertEquals("Argentina", paises.get(0).nombre());
        assertEquals("+54", paises.get(0).indicativo());
        assertEquals("+57", paises.get(1).indicativo());
        assertEquals("EC", paises.get(2).iso2());
        assertNull(paises.get(2).indicativo());
        m.server().verify();
    }

    @Test void ciudadesOrdenadasConAcentos() {
        Montaje m = montar("k");
        m.server().expect(requestTo(BASE + "/countries/CO/states/SAN/cities"))
                .andRespond(withSuccess("""
                        [{"id":3,"name":"Socorro","kind":"settlement"},{"id":1,"name":"Barichara"},{"id":2,"name":"Girón"}]""",
                        MediaType.APPLICATION_JSON));
        var ciudades = m.provider().ciudades("CO", "SAN");
        assertEquals("Barichara", ciudades.get(0).nombre());
        assertEquals("Girón", ciudades.get(1).nombre());
        assertEquals(2L, ciudades.get(1).id());
    }

    @Test void padreInexistenteDevuelveListaVacia() {
        Montaje m = montar("k");
        m.server().expect(requestTo(BASE + "/countries/XX/states")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertTrue(m.provider().departamentos("XX").isEmpty());
    }

    @Test void cupoAgotadoOErrorDelServidorDevuelve503() {
        Montaje m = montar("k");
        m.server().expect(requestTo(BASE + "/countries")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        UbicacionNoDisponibleException ex = assertThrows(UbicacionNoDisponibleException.class, () -> m.provider().paises());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
        Montaje m2 = montar("k");
        m2.server().expect(requestTo(BASE + "/countries")).andRespond(withServerError());
        assertThrows(UbicacionNoDisponibleException.class, () -> m2.provider().paises());
    }

    @Test void sinClaveNoLlamaALaApi() {
        Montaje m = montar("");
        assertThrows(UbicacionNoDisponibleException.class, () -> m.provider().paises());
        m.server().verify();   // ninguna petición
    }

    @Configuration @EnableCaching
    static class ConfigCache {
        static RestClient.Builder builder = RestClient.builder();
        static MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        @Bean CacheManager cacheManager() { return new ConcurrentMapCacheManager(); }
        @Bean CountryStateCityProvider provider() { return new CountryStateCityProvider(builder, BASE, "k", true); }
    }

    @Test void segundaConsultaUsaLaCache() {
        ConfigCache.server.expect(requestTo(BASE + "/countries/CO/states"))
                .andRespond(withSuccess("[{\"iso2\":\"SAN\",\"name\":\"Santander\"}]", MediaType.APPLICATION_JSON));
        try (var ctx = new AnnotationConfigApplicationContext(ConfigCache.class)) {
            UbicacionProvider provider = ctx.getBean(UbicacionProvider.class);
            assertEquals("Santander", provider.departamentos("CO").get(0).nombre());
            assertEquals("Santander", provider.departamentos("CO").get(0).nombre());   // sin segunda petición
        }
        ConfigCache.server.verify();
    }
}
