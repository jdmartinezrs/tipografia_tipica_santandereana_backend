package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.tipografia.model.FontFile;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class FontFileValidator {
    public static final int MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024;

    public ValidatedFont validate(String filename, byte[] data) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("El archivo está vacío");
        }
        if (data.length > MAX_FILE_SIZE_BYTES) {
            throw new IllegalArgumentException("El archivo supera el tamaño máximo de 10 MB");
        }
        String extension = extensionOf(filename);
        FontFile.Formato formato = detectFormat(data);
        if (!extension.equalsIgnoreCase(formato.name())) {
            throw new IllegalArgumentException("La extensión del archivo no coincide con su formato real");
        }
        if ((formato == FontFile.Formato.TTF || formato == FontFile.Formato.OTF) && hasFvarTable(data)) {
            throw new IllegalArgumentException("Fuente variable no soportada; usa instancias estáticas");
        }
        return new ValidatedFont(formato, contentType(formato));
    }

    private FontFile.Formato detectFormat(byte[] data) {
        if (startsWith(data, new byte[] {0, 1, 0, 0}) || startsWith(data, "true")) {
            return FontFile.Formato.TTF;
        }
        if (startsWith(data, "OTTO")) return FontFile.Formato.OTF;
        if (startsWith(data, "wOFF")) return FontFile.Formato.WOFF;
        if (startsWith(data, "wOF2")) return FontFile.Formato.WOFF2;
        throw new IllegalArgumentException("Magic bytes no reconocidos; se esperaba TTF, OTF, WOFF o WOFF2");
    }

    private String extensionOf(String filename) {
        if (filename == null) throw new IllegalArgumentException("Nombre de archivo vacío");
        String baseName = filename.replace('\\', '/');
        baseName = baseName.substring(baseName.lastIndexOf('/') + 1);
        int dot = baseName.lastIndexOf('.');
        if (dot <= 0 || dot == baseName.length() - 1) {
            throw new IllegalArgumentException("El archivo debe tener una extensión .ttf, .otf, .woff o .woff2");
        }
        return baseName.substring(dot + 1).toUpperCase(Locale.ROOT);
    }

    private boolean hasFvarTable(byte[] data) {
        if (data.length < 12) throw malformedSfnt();
        int tableCount = unsignedShort(data, 4);
        long directoryEnd = 12L + 16L * tableCount;
        if (directoryEnd > data.length) throw malformedSfnt();
        for (int index = 0; index < tableCount; index++) {
            int tagOffset = 12 + index * 16;
            if (data[tagOffset] == 'f' && data[tagOffset + 1] == 'v'
                    && data[tagOffset + 2] == 'a' && data[tagOffset + 3] == 'r') {
                return true;
            }
        }
        return false;
    }

    private IllegalArgumentException malformedSfnt() {
        return new IllegalArgumentException("Cabecera de fuente TTF/OTF inválida");
    }

    private int unsignedShort(byte[] data, int offset) {
        return ((data[offset] & 0xff) << 8) | (data[offset + 1] & 0xff);
    }

    private boolean startsWith(byte[] data, String prefix) {
        return startsWith(data, prefix.getBytes(StandardCharsets.US_ASCII));
    }

    private boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) return false;
        }
        return true;
    }

    private String contentType(FontFile.Formato formato) {
        return switch (formato) {
            case TTF -> "font/ttf";
            case OTF -> "font/otf";
            case WOFF -> "font/woff";
            case WOFF2 -> "font/woff2";
        };
    }

    public record ValidatedFont(FontFile.Formato formato, String contentType) {}
}
