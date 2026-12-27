package com.miproyecto.backend.compra.wompi;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * RF-16 RN-1 · Lo único que se lee de una transacción de Wompi. Los datos del medio de pago
 * (marca, últimos dígitos, titular) se descartan al leer la respuesta.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Transaccion(String id, String status, String reference, @JsonProperty("amount_in_cents") Long amountInCents,
        String currency, @JsonProperty("payment_method_type") String paymentMethodType) {}
