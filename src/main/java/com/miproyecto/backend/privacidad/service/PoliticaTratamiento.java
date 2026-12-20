package com.miproyecto.backend.privacidad.service;

import com.miproyecto.backend.privacidad.dto.PrivacidadDtos.PoliticaResponse;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** RNF-01 RN-3 · Versión vigente de la Política de tratamiento de datos personales. */
@Component
public class PoliticaTratamiento {
    private final String version;
    private final LocalDate vigenteDesde;

    public PoliticaTratamiento(@Value("${app.privacidad.politica-version:1.0}") String version,
            @Value("${app.privacidad.politica-vigente-desde:2026-12-20}") LocalDate vigenteDesde) {
        this.version = version; this.vigenteDesde = vigenteDesde;
    }

    public String version() { return version; }
    public PoliticaResponse respuesta() { return new PoliticaResponse(version, vigenteDesde); }
}
