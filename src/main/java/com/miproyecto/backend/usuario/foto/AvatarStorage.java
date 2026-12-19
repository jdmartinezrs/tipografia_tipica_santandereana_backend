package com.miproyecto.backend.usuario.foto;

import com.miproyecto.backend.config.SupabaseProperties;
import com.miproyecto.backend.storage.FontStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** RF-05 · Fotos de perfil en el bucket público de avatares (reutiliza el cliente de Supabase Storage). */
@Component
public class AvatarStorage {
    private static final Logger log = LoggerFactory.getLogger(AvatarStorage.class);
    private final FontStorage storage;
    private final String bucket;

    public AvatarStorage(FontStorage storage, SupabaseProperties properties) {
        this.storage = storage;
        this.bucket = properties.getBucketAvatares();
    }

    public void guardar(String key, byte[] data, String contentType) { storage.save(bucket, key, data, contentType); }

    /** Borrado de limpieza: un fallo no debe romper la petición, solo se registra. */
    public void borrarSilencioso(String key) {
        if (key == null) return;
        try { storage.delete(bucket, key); }
        catch (RuntimeException e) { log.warn("No se pudo borrar la foto de perfil {} del bucket {}: {}", key, bucket, e.getMessage()); }
    }

    public String url(String key) { return key == null ? null : storage.publicUrl(bucket, key); }
}
