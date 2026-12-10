package com.miproyecto.backend.tipografia.dto;

import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;

public record FontUploadResult(
        String archivo,
        Estado estado,
        String peso,
        Estilo estilo,
        FontFile.Formato formato,
        String motivo,
        String aviso,
        boolean tienePreview) {

    public enum Estado { CREADO, ACTUALIZADO, RECHAZADO }
}
