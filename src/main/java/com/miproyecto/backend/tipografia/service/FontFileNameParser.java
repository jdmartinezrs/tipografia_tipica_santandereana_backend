package com.miproyecto.backend.tipografia.service;

import com.miproyecto.backend.tipografia.model.Estilo;
import java.util.Locale;
import java.util.Map;

public class FontFileNameParser {
    private static final Map<String, String> WEIGHTS = Map.ofEntries(
            Map.entry("thin", "Thin"),
            Map.entry("extralight", "ExtraLight"),
            Map.entry("light", "Light"),
            Map.entry("regular", "Regular"),
            Map.entry("medium", "Medium"),
            Map.entry("semibold", "SemiBold"),
            Map.entry("bold", "Bold"),
            Map.entry("extrabold", "ExtraBold"),
            Map.entry("black", "Black"));

    public ParsedName parse(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Nombre de archivo vacío");
        }
        String baseName = filename.replace('\\', '/');
        baseName = baseName.substring(baseName.lastIndexOf('/') + 1);
        int extensionStart = baseName.lastIndexOf('.');
        if (extensionStart <= 0) {
            throw new IllegalArgumentException("El nombre de archivo no contiene una extensión válida");
        }
        String withoutExtension = baseName.substring(0, extensionStart);
        int separator = withoutExtension.lastIndexOf('-');
        String token = withoutExtension.substring(separator + 1);

        String normalized = token.toLowerCase(Locale.ROOT);
        Estilo estilo = Estilo.NORMAL;
        if (normalized.endsWith("italic")) {
            estilo = Estilo.ITALICA;
            token = token.substring(0, token.length() - "Italic".length());
            normalized = token.toLowerCase(Locale.ROOT);
        }
        if (normalized.isEmpty()) {
            return new ParsedName("Regular", estilo);
        }
        String weight = WEIGHTS.get(normalized);
        if (weight == null) {
            throw new IllegalArgumentException("No se pudo mapear el peso del nombre de archivo: " + token);
        }
        return new ParsedName(weight, estilo);
    }

    public record ParsedName(String weight, Estilo estilo) {}
}
