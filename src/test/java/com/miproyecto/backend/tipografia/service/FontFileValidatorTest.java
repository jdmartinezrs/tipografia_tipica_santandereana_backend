package com.miproyecto.backend.tipografia.service;

import static org.junit.jupiter.api.Assertions.*;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import com.miproyecto.backend.tipografia.model.FontFile;

class FontFileValidatorTest {
    private final FontFileValidator validator = new FontFileValidator();

    @Test void detectsMagicAndChecksExtension() {
        assertEquals(FontFile.Formato.WOFF2, validator.validate("a.woff2", new byte[] {'w','O','F','2'}).formato());
        byte[] otf = new byte[12];
        otf[0] = 'O'; otf[1] = 'T'; otf[2] = 'T'; otf[3] = 'O';
        assertEquals(FontFile.Formato.OTF, validator.validate("a.otf", otf).formato());
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate("a.ttf", new byte[] {'w','O','F','F'}));
    }

    @Test void rejectsVariableSfnt() {
        byte[] sfnt = new byte[28];
        sfnt[0] = 0; sfnt[1] = 1; sfnt[2] = 0; sfnt[3] = 0;
        sfnt[5] = 1;
        sfnt[12] = 'f'; sfnt[13] = 'v'; sfnt[14] = 'a'; sfnt[15] = 'r';
        assertEquals("Fuente variable no soportada; usa instancias estáticas",
                assertThrows(IllegalArgumentException.class, () -> validator.validate("a.ttf", sfnt)).getMessage());
    }

    @Test void validatesSmokeFonts() throws Exception {
        for (String resource : new String[] {"/smoke/roboto-regular.ttf", "/smoke/roboto-regular.woff2"}) {
            byte[] data;
            try (InputStream in = getClass().getResourceAsStream(resource)) {
                assertNotNull(in, resource);
                data = in.readAllBytes();
            }
            String extension = resource.endsWith(".ttf") ? "ttf" : "woff2";
            assertEquals(extension.toUpperCase(), validator.validate("Roboto-Regular." + extension, data).formato().name());
        }
    }
}
