package com.miproyecto.backend.storage;

public class StorageException extends RuntimeException {
    private final int status;
    private final String responseBody;

    public StorageException(int status, String responseBody) {
        super("Supabase Storage request failed (HTTP " + status + "): " + responseBody);
        this.status = status;
        this.responseBody = responseBody;
    }

    public int getStatus() {
        return status;
    }

    public String getResponseBody() {
        return responseBody;
    }
}
