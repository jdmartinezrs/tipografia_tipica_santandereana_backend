package com.miproyecto.backend.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.miproyecto.backend.config.SupabaseProperties;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.client.RestClient;

class SupabaseFontStorageSmokeTest {
    private static final String PRIVATE_BUCKET = "fuentes-tipograficas";
    private static final String PREVIEW_BUCKET = "fuentes-previews";
    private static final String TTF_KEY = "smoke/roboto-regular.ttf";
    private static final String WOFF2_KEY = "smoke/roboto-regular.woff2";

    @Test
    @EnabledIfEnvironmentVariable(named = "SUPABASE_SECRET_KEY", matches = ".+")
    void uploadsSignsAndDeletesFontObjects() throws Exception {
        SupabaseProperties properties = properties();
        SupabaseFontStorage storage = new SupabaseFontStorage(properties, RestClient.builder());
        HttpClient http = HttpClient.newHttpClient();
        try (InputStream ttf = getClass().getResourceAsStream("/smoke/roboto-regular.ttf");
                InputStream woff2 = getClass().getResourceAsStream("/smoke/roboto-regular.woff2")) {
            assertThat(ttf).as("TTF smoke asset").isNotNull();
            assertThat(woff2).as("WOFF2 smoke asset").isNotNull();
            storage.save(PRIVATE_BUCKET, TTF_KEY, ttf.readAllBytes(), "font/ttf");
            storage.save(PREVIEW_BUCKET, WOFF2_KEY, woff2.readAllBytes(), "font/woff2");

            HttpResponse<Void> signed = http.send(HttpRequest.newBuilder(URI.create(
                            storage.signedUrl(PRIVATE_BUCKET, TTF_KEY, 60)))
                    .GET().build(), HttpResponse.BodyHandlers.discarding());
            assertThat(signed.statusCode()).isEqualTo(200);

            HttpResponse<Void> directPrivate = http.send(HttpRequest.newBuilder(URI.create(
                            storage.publicUrl(PRIVATE_BUCKET, TTF_KEY)))
                    .GET().build(), HttpResponse.BodyHandlers.discarding());
            assertThat(directPrivate.statusCode()).isNotEqualTo(200);

            HttpResponse<Void> publicPreview = http.send(HttpRequest.newBuilder(URI.create(
                            storage.publicUrl(PREVIEW_BUCKET, WOFF2_KEY)))
                    .GET().build(), HttpResponse.BodyHandlers.discarding());
            assertThat(publicPreview.statusCode()).isEqualTo(200);
        } finally {
            try {
                storage.delete(PRIVATE_BUCKET, TTF_KEY);
            } finally {
                storage.delete(PREVIEW_BUCKET, WOFF2_KEY);
            }
        }
    }

    private SupabaseProperties properties() throws Exception {
        Properties app = new Properties();
        try (InputStream stream = getClass().getResourceAsStream("/application.properties")) {
            app.load(stream);
        }
        SupabaseProperties properties = new SupabaseProperties();
        properties.setUrl(app.getProperty("supabase.url"));
        properties.setSecretKey(System.getenv("SUPABASE_SECRET_KEY"));
        properties.setBucketPrivate(PRIVATE_BUCKET);
        properties.setBucketPreview(PREVIEW_BUCKET);
        return properties;
    }
}
