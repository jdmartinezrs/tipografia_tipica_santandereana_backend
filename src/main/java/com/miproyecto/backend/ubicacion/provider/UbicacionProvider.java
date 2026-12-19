package com.miproyecto.backend.ubicacion.provider;

import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.*;
import java.util.List;

/**
 * Fuente de datos geográficos. Hoy CountryStateCity; cambiar de proveedor solo requiere otra implementación.
 * Un padre inexistente devuelve lista vacía; si el servicio no responde se lanza {@link UbicacionNoDisponibleException}.
 */
public interface UbicacionProvider {
    List<PaisResponse> paises();
    List<DepartamentoResponse> departamentos(String paisIso2);
    List<CiudadResponse> ciudades(String paisIso2, String departamentoIso);
}
