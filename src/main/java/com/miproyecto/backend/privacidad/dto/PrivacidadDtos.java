package com.miproyecto.backend.privacidad.dto;

import com.miproyecto.backend.privacidad.model.Consentimiento;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class PrivacidadDtos {
    private PrivacidadDtos() {}

    public record PoliticaResponse(String version, LocalDate vigenteDesde) {}

    public record ConsentimientoResponse(Consentimiento.Tipo tipo, String versionPolitica, boolean aceptado, OffsetDateTime fecha) {
        public static ConsentimientoResponse de(Consentimiento c) {
            return new ConsentimientoResponse(c.getTipo(), c.getVersionPolitica(), c.isAceptado(), c.getFecha());
        }
    }

    /**
     * @param requiereAceptar true si no ha aceptado la versión vigente (RN-4)
     * @param marketing       autorización opcional para novedades y promociones (RN-6)
     */
    public record PrivacidadResponse(String versionVigente, String versionAceptada, OffsetDateTime aceptadaEn,
            boolean requiereAceptar, boolean marketing, List<ConsentimientoResponse> historial) {}

    public record AceptarPoliticaRequest(@NotBlank String version) {}
    public record MarketingRequest(@NotNull Boolean acepta) {}
    public record EliminarCuentaRequest(@NotBlank String password) {}

    /** Origen de la solicitud, guardado como prueba de la autorización. */
    public record Origen(String ip, String userAgent) {}
}
