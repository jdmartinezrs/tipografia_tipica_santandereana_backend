package com.miproyecto.backend.tipografia.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;

class WoffConverterTest {
    private static final byte[] WOFF2_SIGNATURE = {'w', 'O', 'F', '2'};

    @Test
    void convertsRobotoToSmallerWoff2Preview() throws IOException {
        PythonExecutableResolver.Resolution python = PythonExecutableResolver.resolve(new StandardEnvironment());
        WoffConverter converter = new WoffConverter(python);
        WoffConverter.Availability availability = converter.checkFontTools(Duration.ofSeconds(10));
        if (!availability.available()) {
            String reason = "Python/fontTools no disponible con '" + python.executable() + "': "
                    + availability.reason();
            if (python.explicitlyConfigured()) {
                assertTrue(false, "Configuración explícita de font.converter.python inválida. " + reason);
            }
            Assumptions.assumeTrue(false, "Test de Roboto omitido: " + reason
                    + ". Configura font.converter.python o FONT_CONVERTER_PYTHON para ejecutarlo.");
        }

        byte[] original;
        try (InputStream stream = getClass().getResourceAsStream("/smoke/roboto-regular.ttf")) {
            assertTrue(stream != null, "Falta el recurso de prueba Roboto.");
            original = stream.readAllBytes();
        }

        byte[] converted = converter.toPreviewWoff2(original, "TTF");

        assertArrayEquals(WOFF2_SIGNATURE, Arrays.copyOf(converted, WOFF2_SIGNATURE.length));
        assertTrue(converted.length < original.length,
                "El WOFF2 de preview debe pesar menos que el TTF original.");
    }

    @Test
    void rejectsInvalidFontBytes() {
        WoffConverter converter = new WoffConverter(PythonExecutableResolver.resolve(new StandardEnvironment()));
        assertThrows(FontConversionException.class,
                () -> converter.toPreviewWoff2("esto no es una fuente".getBytes(), "TTF"));
    }

    @Test
    void missingPythonExecutableFailsWithoutHanging() {
        WoffConverter converter = new WoffConverter(new PythonExecutableResolver.Resolution(
                "font-converter-python-command-that-does-not-exist", true));
        assertThrows(FontConversionException.class,
                () -> converter.toPreviewWoff2(new byte[] {0, 1, 0, 0}, "TTF"));
    }
}
