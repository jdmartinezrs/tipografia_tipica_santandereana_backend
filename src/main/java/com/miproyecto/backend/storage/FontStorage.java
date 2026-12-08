package com.miproyecto.backend.storage;

public interface FontStorage {
    void save(String bucket, String key, byte[] data, String contentType);

    String signedUrl(String bucket, String key, int seconds);

    void delete(String bucket, String key);

    String publicUrl(String bucket, String key);
}
