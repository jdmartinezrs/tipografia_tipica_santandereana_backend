package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.config.SupabaseProperties;
import com.miproyecto.backend.storage.FontStorage;
import com.miproyecto.backend.tipografia.dto.FontUploadResult;
import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
public class FontUploadService {
    private final FontUploadPersistenceService persistence;
    private final FontStorage storage;
    private final SupabaseProperties supabase;
    private final ObjectMapper objectMapper;
    private final WoffConverter converter;
    private final FontFileNameParser nameParser = new FontFileNameParser();
    private final FontFileValidator validator = new FontFileValidator();

    public FontUploadService(FontUploadPersistenceService persistence, FontStorage storage,
            SupabaseProperties supabase, ObjectMapper objectMapper, WoffConverter converter) {
        this.persistence = persistence;
        this.storage = storage;
        this.supabase = supabase;
        this.objectMapper = objectMapper;
        this.converter = converter;
    }

    public List<FontUploadResult> upload(Long tipografiaId, List<MultipartFile> files,
            BigDecimal defaultPrice, String pricesJson) {
        boolean gratuita = persistence.esGratuita(tipografiaId);
        if (!gratuita && !precioValido(defaultPrice)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "precio debe ser al menos 0.01, con máximo 10 enteros y 2 decimales");
        }
        if (files == null || files.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe enviar al menos un archivo");
        }
        Map<String, BigDecimal> overrides = gratuita ? Map.of() : parsePrices(pricesJson);
        String slug = loadSlug(tipografiaId);
        List<FontUploadResult> results = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            results.add(processOne(tipografiaId, slug, file, gratuita ? null : defaultPrice, overrides));
        }
        return List.copyOf(results);
    }

    private String loadSlug(Long tipografiaId) {
        return persistence.slug(tipografiaId);
    }

    private FontUploadResult processOne(Long tipografiaId, String slug, MultipartFile file,
            BigDecimal defaultPrice, Map<String, BigDecimal> overrides) {
        String filename = safeFilename(file == null ? null : file.getOriginalFilename());
        String weight = null;
        Estilo estilo = null;
        FontFile.Formato formato = null;
        List<StoredObject> attemptedUploads = new ArrayList<>();
        boolean originalAlreadyExists = false;
        boolean previewAlreadyExists = false;
        String aviso = null;
        try {
            if (file == null) throw new IllegalArgumentException("Archivo vacío");
            if (file.getSize() > FontFileValidator.MAX_FILE_SIZE_BYTES) {
                throw new IllegalArgumentException("El archivo supera el tamaño máximo de 10 MB");
            }
            byte[] data = read(file);
            FontFileValidator.ValidatedFont valid = validator.validate(filename, data);
            formato = valid.formato();
            FontFileNameParser.ParsedName parsed = nameParser.parse(filename);
            weight = parsed.weight();
            estilo = parsed.estilo();
            String fontKey = "fonts/" + slug + "/" + storagePart(weight) + "-" + storagePart(estilo.name())
                    + "." + formato.name().toLowerCase(Locale.ROOT);
            originalAlreadyExists = persistence.fileAlreadyExists(tipografiaId, weight, estilo, formato);
            previewAlreadyExists = persistence.previewAlreadyExists(tipografiaId, weight, estilo);
            BigDecimal override = overrides.get(filename);
            String previewKey = null;
            String previewUrl = null;
            byte[] previewData = null;
            if (formato == FontFile.Formato.WOFF2) {
                previewKey = "previews/" + slug + "/" + storagePart(weight) + "-"
                        + storagePart(estilo.name()) + ".woff2";
                previewData = data;
            } else if (formato == FontFile.Formato.TTF || formato == FontFile.Formato.OTF) {
                previewKey = "previews/" + slug + "/" + storagePart(weight) + "-"
                        + storagePart(estilo.name()) + ".woff2";
                try {
                    previewData = converter.toPreviewWoff2(data, formato.name());
                } catch (RuntimeException conversionFailure) {
                    aviso = "Archivo guardado sin vista previa: " + shortReason(conversionFailure);
                    previewKey = null;
                }
            }
            if (previewKey != null && previewData != null) {
                previewUrl = storage.publicUrl(supabase.getBucketPreview(), previewKey);
            }

            if (!originalAlreadyExists) {
                attemptedUploads.add(new StoredObject(supabase.getBucketPrivate(), fontKey));
            }
            storage.save(supabase.getBucketPrivate(), fontKey, data, valid.contentType());
            if (previewKey != null && previewData != null) {
                if (!previewAlreadyExists) {
                    attemptedUploads.add(new StoredObject(supabase.getBucketPreview(), previewKey));
                }
                storage.save(supabase.getBucketPreview(), previewKey, previewData, "font/woff2");
            }

            FontUploadPersistenceService.PersistedFile persisted = persistence.persist(tipografiaId, weight, estilo,
                    formato, fontKey, sha256(data), sizeKb(data.length), defaultPrice, override, previewUrl);
            return new FontUploadResult(filename, persisted.estado(), weight, estilo, formato, null, aviso,
                    previewUrl != null);
        } catch (IllegalArgumentException ex) {
            compensate(attemptedUploads);
            return rejected(filename, weight, estilo, formato, ex.getMessage());
        } catch (RuntimeException ex) {
            compensate(attemptedUploads);
            return rejected(filename, weight, estilo, formato, "No se pudo guardar el archivo");
        }
    }

    private byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new IllegalArgumentException("No se pudo leer el archivo");
        }
    }

    private void compensate(List<StoredObject> objects) {
        for (StoredObject object : objects) {
            try {
                storage.delete(object.bucket(), object.key());
            } catch (RuntimeException ignored) {
                // Do not replace the per-file failure with a compensation error.
            }
        }
    }

    /** RF-15 · Lo que cabe en NUMERIC(12,2) sin redondear: 0.004 se guardaría como 0.00. */
    private static boolean precioValido(BigDecimal precio) {
        if (precio == null || precio.signum() <= 0) return false;
        BigDecimal p = precio.stripTrailingZeros();
        return p.scale() <= 2 && p.precision() - p.scale() <= 10;
    }

    private Map<String, BigDecimal> parsePrices(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            Object parsed = objectMapper.readValue(json, Map.class);
            if (!(parsed instanceof Map<?, ?> map)) throw new IllegalArgumentException();
            Map<String, BigDecimal> prices = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String name) || !(entry.getValue() instanceof Number number)) {
                    throw new IllegalArgumentException();
                }
                BigDecimal price = new BigDecimal(number.toString());
                if (!precioValido(price)) throw new IllegalArgumentException();
                prices.put(safeFilename(name), price);
            }
            return prices;
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "precios debe ser un objeto JSON con precios de al menos 0.01, con máximo 10 enteros y 2 decimales");
        }
    }

    private String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 no está disponible", impossible);
        }
    }

    private BigDecimal sizeKb(int bytes) {
        return BigDecimal.valueOf(bytes).divide(BigDecimal.valueOf(1024), 2, RoundingMode.HALF_UP);
    }

    private String storagePart(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    private String safeFilename(String filename) {
        if (filename == null) return "";
        String normalized = filename.replace('\\', '/');
        return normalized.substring(normalized.lastIndexOf('/') + 1);
    }

    private FontUploadResult rejected(String filename, String weight, Estilo estilo,
            FontFile.Formato formato, String reason) {
        return new FontUploadResult(filename, FontUploadResult.Estado.RECHAZADO,
                weight, estilo, formato, reason == null ? "Archivo rechazado" : reason, null, false);
    }

    private String shortReason(RuntimeException failure) {
        String reason = failure.getMessage();
        if (reason == null || reason.isBlank()) return "falló la conversión";
        reason = reason.replaceAll("[\\r\\n]+", " ").trim();
        return reason.length() > 120 ? reason.substring(0, 120) : reason;
    }

    private record StoredObject(String bucket, String key) {}
}
