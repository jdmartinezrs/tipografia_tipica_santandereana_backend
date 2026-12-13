package com.miproyecto.backend.tipografia.service;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class FontFileNameParserTest {
    private final FontFileNameParser parser = new FontFileNameParser();

    @Test void parsesExpectedWeightsAndStyles() {
        assertParsed("Roboto-Bold.ttf", "Bold", "NORMAL");
        assertParsed("Roboto-BoldItalic.ttf", "Bold", "ITALICA");
        assertParsed("Roboto-Italic.ttf", "Regular", "ITALICA");
        assertParsed("Roboto-Regular.ttf", "Regular", "NORMAL");
        assertParsed("Roboto-ExtraLight.ttf", "ExtraLight", "NORMAL");
        assertParsed("Roboto-ExtraLightItalic.ttf", "ExtraLight", "ITALICA");
        assertParsed("Roboto_Condensed-Light.ttf", "Light", "NORMAL");
    }

    @Test void rejectsUnknownWeight() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> parser.parse("Roboto-Semilight.ttf"));
        assertTrue(ex.getMessage().contains("No se pudo mapear"));
    }

    private void assertParsed(String filename, String weight, String style) {
        var parsed = parser.parse(filename);
        assertEquals(weight, parsed.weight());
        assertEquals(style, parsed.estilo().name());
    }
}
