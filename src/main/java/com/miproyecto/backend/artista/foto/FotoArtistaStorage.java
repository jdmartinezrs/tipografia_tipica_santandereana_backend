package com.miproyecto.backend.artista.foto;

import com.miproyecto.backend.config.SupabaseProperties;
import com.miproyecto.backend.storage.FontStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** RF-10 · Fotos de artistas en su bucket público (reutiliza el cliente de Supabase Storage). */
@Component
public class FotoArtistaStorage {
    private static final Logger log = LoggerFactory.getLogger(FotoArtistaStorage.class);
    private final FontStorage storage;
    private final String bucket;

    public FotoArtistaStorage(FontStorage storage, SupabaseProperties properties) {
        this.storage = storage;
        this.bucket = properties.getBucketArtistas();
    }

    /** Guarda la foto y devuelve su URL pública. */
    public String guardar(String key, byte[] data, String contentType) {
        storage.save(bucket, key, data, contentType);
        return storage.publicUrl(bucket, key);
    }

    /** RN-9 · Solo borra archivos de este bucket; una URL externa se ignora. Un fallo no rompe la petición. */
    public void borrarSilencioso(String url) {
        String prefijo = storage.publicUrl(bucket, "");
        if (url == null || !url.startsWith(prefijo) || url.length() == prefijo.length()) return;
        String key = url.substring(prefijo.length());
        try { storage.delete(bucket, key); }
        catch (RuntimeException e) { log.warn("No se pudo borrar la foto {} del bucket {}: {}", key, bucket, e.getMessage()); }
    }
}
