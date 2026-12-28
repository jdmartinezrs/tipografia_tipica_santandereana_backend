package com.miproyecto.backend.descarga.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.miproyecto.backend.config.SupabaseProperties;
import com.miproyecto.backend.descarga.service.BibliotecaService.Permiso;
import com.miproyecto.backend.descarga.service.BibliotecaService.Permitido;
import com.miproyecto.backend.storage.FontStorage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** RF-24 · Prepara la entrega completa antes de responder: si el almacenamiento falla, el cliente ve el error y no un archivo roto. */
@Service
public class DescargaService {
    static final int MAXIMO = 30;                                                                                     // RN-10
    private static final Logger log = LoggerFactory.getLogger(DescargaService.class);
    /** Quien la recibe debe borrar {@code archivo}. */
    public record Entrega(String nombre, String tipo, Path archivo) {}

    private final BibliotecaService biblioteca;
    private final FontStorage storage;
    private final SupabaseProperties supabase;
    private final Cache<String, AtomicInteger> recientes = Caffeine.newBuilder().maximumSize(100_000).expireAfterWrite(Duration.ofMinutes(10)).build();

    public DescargaService(BibliotecaService biblioteca, FontStorage storage, SupabaseProperties supabase) {
        this.biblioteca = biblioteca; this.storage = storage; this.supabase = supabase;
    }

    public Entrega preparar(String username, Long detalleId, Long archivoId, String ip) {
        Permiso permiso = biblioteca.autorizar(username, detalleId, archivoId);
        if (recientes.get(username.toLowerCase(java.util.Locale.ROOT), u -> new AtomicInteger()).incrementAndGet() > MAXIMO)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Hiciste muchas descargas seguidas. Inténtalo de nuevo en unos minutos.");
        Path temporal = null;
        try {
            temporal = Files.createTempFile("descarga-", ".tmp");
            if (archivoId != null) Files.write(temporal, leer(permiso.archivos().get(0)));
            else try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporal))) {
                for (Permitido a : permiso.archivos()) {
                    zip.putNextEntry(new ZipEntry(a.nombre()));
                    zip.write(leer(a));
                    zip.closeEntry();
                }
            }
            biblioteca.registrar(detalleId, permiso.archivos(), ip);                                                 // RF-25 RN-12
            return archivoId != null ? new Entrega(permiso.archivos().get(0).nombre(), "application/octet-stream", temporal)
                    : new Entrega(permiso.slug() + ".zip", "application/zip", temporal);
        } catch (IOException | RuntimeException e) {
            borrar(temporal);
            if (e instanceof ResponseStatusException conocida) throw conocida;
            log.error("No se pudo preparar la descarga del detalle {}", detalleId, e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No pudimos preparar tu descarga. Inténtalo de nuevo.");
        }
    }

    private byte[] leer(Permitido a) throws IOException {
        byte[] datos = storage.read(supabase.getBucketPrivate(), a.clave());
        if (datos == null || datos.length == 0) throw new IOException("Archivo vacío en el almacenamiento: " + a.id());
        return datos;
    }

    public static void borrar(Path archivo) {
        try { if (archivo != null) Files.deleteIfExists(archivo); }
        catch (IOException e) { log.warn("No se pudo borrar un archivo temporal de descarga", e); }
    }
}
