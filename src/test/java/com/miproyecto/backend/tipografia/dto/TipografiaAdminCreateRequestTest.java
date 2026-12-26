package com.miproyecto.backend.tipografia.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** RF-15 · El precio de familia cabe en NUMERIC(12,2) sin redondearse a cero. */
class TipografiaAdminCreateRequestTest {
    @Test void elPrecioDeFamiliaTieneMaximoDosDecimales() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            for (String precio : List.of("0", "-1", "0.004", "19.999", "10000000000"))
                assertEquals(false, validator.validate(con(new BigDecimal(precio))).isEmpty(), precio);
            for (String precio : List.of("0.01", "19.90", "9999999999.99"))
                assertEquals(true, validator.validate(con(new BigDecimal(precio))).isEmpty(), precio);
            assertEquals(true, validator.validate(con(null)).isEmpty());
        }
    }

    private static TipografiaAdminCreateRequest con(BigDecimal precioFamilia) {
        return new TipografiaAdminCreateRequest("Londrina", null, 1L, 1L, precioFamilia, null);
    }
}
