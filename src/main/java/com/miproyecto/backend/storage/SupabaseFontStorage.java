package com.miproyecto.backend.storage;

import com.miproyecto.backend.config.SupabaseProperties;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;

@Component
public class SupabaseFontStorage implements FontStorage {
    private final SupabaseProperties properties;
    private final RestClient restClient;
    private final String storageBaseUrl;

    public SupabaseFontStorage(SupabaseProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        String supabaseUrl = trimTrailingSlash(properties.getUrl());
        this.storageBaseUrl = supabaseUrl + "/storage/v1";
        this.restClient = restClientBuilder.baseUrl(storageBaseUrl).build();
    }

    @Override
    public void save(String bucket, String key, byte[] data, String contentType) {
        restClient.post().uri(storageUri(objectPath(bucket, key)))
                .header("apikey", properties.getSecretKey())
                .header("x-upsert", "true")
                .contentType(MediaType.parseMediaType(contentType))
                .body(data)
                .retrieve().onStatus(HttpStatusCode::isError,
                        (request, response) -> throwStorageException(response, key))
                .toBodilessEntity();
    }

    @Override
    public byte[] read(String bucket, String key) {
        return restClient.get().uri(storageUri(objectPath(bucket, key)))
                .header("apikey", properties.getSecretKey())
                .retrieve().onStatus(HttpStatusCode::isError,
                        (request, response) -> throwStorageException(response, key))
                .body(byte[].class);
    }

    @Override
    @SuppressWarnings("unchecked")
    public String signedUrl(String bucket, String key, int seconds) {
        Map<String, Object> response = restClient.post().uri(storageUri("/object/sign/" + encodePath(bucket) + "/" + encodePath(key)))
                .header("apikey", properties.getSecretKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expiresIn", seconds))
                .retrieve().onStatus(HttpStatusCode::isError,
                        (request, errorResponse) -> throwStorageException(errorResponse, key))
                .body(Map.class);
        Object signedUrl = response == null ? null : response.get("signedURL");
        if (!(signedUrl instanceof String path) || path.isBlank()) {
            throw new StorageException(200, "Supabase Storage response did not contain signedURL");
        }
        URI suppliedUrl = URI.create(path);
        if (suppliedUrl.isAbsolute()) {
            return suppliedUrl.toString();
        }
        return URI.create(storageBaseUrl + (path.startsWith("/") ? path : "/" + path)).toString();
    }

    @Override
    public void delete(String bucket, String key) {
        restClient.delete().uri(storageUri(objectPath(bucket, key)))
                .header("apikey", properties.getSecretKey())
                .retrieve().onStatus(HttpStatusCode::isError,
                        (request, response) -> throwStorageException(response, key))
                .toBodilessEntity();
    }

    @Override
    public String publicUrl(String bucket, String key) {
        return storageBaseUrl + "/object/public/" + encodePath(bucket) + "/" + encodePath(key);
    }

    private String objectPath(String bucket, String key) {
        return "/object/" + encodePath(bucket) + "/" + encodePath(key);
    }

    private String encodePath(String path) {
        return UriUtils.encodePath(path, StandardCharsets.UTF_8);
    }

    private URI storageUri(String path) {
        return URI.create(storageBaseUrl + path);
    }

    private void throwStorageException(org.springframework.http.client.ClientHttpResponse response, String key)
            throws java.io.IOException {
        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        body = body.replace(key, "[redacted]").replace(encodePath(key), "[redacted]");
        body = body.replace(properties.getSecretKey(), "[redacted]");
        throw new StorageException(response.getStatusCode().value(), body);
    }

    private static String trimTrailingSlash(String url) {
        int end = url.length();
        while (end > 0 && url.charAt(end - 1) == '/') end--;
        return url.substring(0, end);
    }
}
