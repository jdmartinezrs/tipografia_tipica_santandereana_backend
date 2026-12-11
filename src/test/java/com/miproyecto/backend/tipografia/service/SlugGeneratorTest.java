package com.miproyecto.backend.tipografia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SlugGeneratorTest {
    private final SlugGenerator generator = new SlugGenerator();

    @Test void removesAccentsAndEnye() {
        assertEquals("tipografia-tipica-nandu", generator.generate("Tipografía Típica Ñandú"));
    }

    @Test void collapsesRepeatedSpaces() {
        assertEquals("roboto-condensed", generator.generate("Roboto   Condensed"));
    }

    @Test void convertsSymbolsToSingleSeparators() {
        assertEquals("sans-serif", generator.generate("Sans / & Serif"));
    }

    @Test void lowercasesUppercaseLetters() {
        assertEquals("mi-fuente", generator.generate("MI FUENTE"));
    }

    @Test void removesHyphensAtTheEnds() {
        assertEquals("fuente", generator.generate("---Fuente---"));
    }
}
