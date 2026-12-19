package com.miproyecto.backend.ubicacion.service;

import com.miproyecto.backend.ciudad.model.Ciudad;
import com.miproyecto.backend.ciudad.repository.CiudadRepository;
import com.miproyecto.backend.departamento.model.Departamento;
import com.miproyecto.backend.departamento.repository.DepartamentoRepository;
import com.miproyecto.backend.pais.model.Pais;
import com.miproyecto.backend.pais.repository.PaisRepository;
import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.*;
import com.miproyecto.backend.ubicacion.provider.UbicacionProvider;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** RF-04 · Listas desde la API externa y guardado híbrido en las tablas locales pais/departamento/ciudad. */
@Service
public class UbicacionService {
    public static final String MENSAJE_INVALIDA = "La ubicación seleccionada no es válida.";
    private final UbicacionProvider provider;
    private final PaisRepository paisRepository;
    private final DepartamentoRepository departamentoRepository;
    private final CiudadRepository ciudadRepository;

    public UbicacionService(UbicacionProvider provider, PaisRepository paisRepository,
            DepartamentoRepository departamentoRepository, CiudadRepository ciudadRepository) {
        this.provider = provider; this.paisRepository = paisRepository;
        this.departamentoRepository = departamentoRepository; this.ciudadRepository = ciudadRepository;
    }

    public List<PaisResponse> paises() { return provider.paises(); }

    public List<DepartamentoResponse> departamentos(String paisIso2) {
        return provider.departamentos(codigo(paisIso2, "[A-Za-z]{2}"));
    }

    public List<CiudadResponse> ciudades(String paisIso2, String departamentoIso) {
        return provider.ciudades(codigo(paisIso2, "[A-Za-z]{2}"), codigo(departamentoIso, "[A-Za-z0-9]{1,10}"));
    }

    /**
     * Comprueba que la ciudad pertenece al departamento y este al país (RN-5) y devuelve la ciudad local,
     * creándola junto con su país y departamento la primera vez que alguien la elige.
     */
    @Transactional
    public Ciudad resolver(UbicacionRequest r) {
        String paisIso = codigo(r.paisIso2(), "[A-Za-z]{2}");
        String depIso = codigo(r.departamentoIso(), "[A-Za-z0-9]{1,10}");
        PaisResponse pais = provider.paises().stream().filter(p -> p.iso2().equals(paisIso)).findFirst().orElseThrow(UbicacionService::invalida);
        DepartamentoResponse dep = provider.departamentos(paisIso).stream().filter(d -> d.iso().equals(depIso)).findFirst().orElseThrow(UbicacionService::invalida);
        CiudadResponse ciudad = provider.ciudades(paisIso, depIso).stream().filter(c -> c.id() == r.ciudadId()).findFirst().orElseThrow(UbicacionService::invalida);

        Pais paisLocal = paisRepository.findByCodigoIsoIgnoreCase(paisIso).orElseGet(() -> {
            Pais p = new Pais(); p.setCodigoIso(paisIso); p.setNombre(recortar(pais.nombre())); return p;
        });
        if (paisLocal.getEstado() == Pais.Estado.INACTIVO) throw invalida();
        if (paisLocal.getIndicativo() == null) paisLocal.setIndicativo(pais.indicativo());
        paisLocal = paisRepository.save(paisLocal);

        Long paisId = paisLocal.getPaisId();
        Pais paisFinal = paisLocal;
        // Busca por código; si no, por nombre (filas que ya existían antes de la API) y les asigna el código.
        Departamento depLocal = departamentoRepository.findByPaisPaisIdAndCodigoIgnoreCase(paisId, depIso)
                .or(() -> departamentoRepository.findFirstByPaisPaisIdAndNombreIgnoreCase(paisId, recortar(dep.nombre())))
                .orElseGet(() -> { Departamento d = new Departamento(); d.setPais(paisFinal); d.setNombre(recortar(dep.nombre())); return d; });
        if (depLocal.getCodigo() == null) { depLocal.setCodigo(depIso); depLocal = departamentoRepository.save(depLocal); }
        if (depLocal.getEstado() == Departamento.Estado.INACTIVO) throw invalida();

        Departamento depFinal = depLocal;
        Ciudad ciudadLocal = ciudadRepository.findByCodigoExterno(ciudad.id())
                .or(() -> ciudadRepository.findFirstByDepartamentoDepartamentoIdAndNombreIgnoreCase(depFinal.getDepartamentoId(), recortar(ciudad.nombre()))
                        .filter(c -> c.getCodigoExterno() == null))
                .orElseGet(() -> { Ciudad c = new Ciudad(); c.setDepartamento(depFinal); c.setNombre(recortar(ciudad.nombre())); return c; });
        if (ciudadLocal.getCodigoExterno() == null) { ciudadLocal.setCodigoExterno(ciudad.id()); ciudadLocal = ciudadRepository.save(ciudadLocal); }
        if (ciudadLocal.getEstado() == Ciudad.Estado.INACTIVO) throw invalida();
        return ciudadLocal;
    }

    /** Ubicación de una ciudad local, o null si no tiene códigos externos (ciudades antiguas). */
    public static UbicacionResponse aRespuesta(Ciudad c) {
        if (c == null || c.getCodigoExterno() == null) return null;
        Departamento d = c.getDepartamento(); Pais p = d.getPais();
        if (d.getCodigo() == null) return null;
        return new UbicacionResponse(new PaisResponse(p.getCodigoIso(), p.getNombre(), p.getIndicativo()),
                new DepartamentoResponse(d.getCodigo(), d.getNombre()), new CiudadResponse(c.getCodigoExterno(), c.getNombre()));
    }

    private static String codigo(String valor, String patron) {
        if (valor == null || !valor.trim().matches(patron)) throw invalida();
        return valor.trim().toUpperCase(Locale.ROOT);
    }

    private static String recortar(String nombre) { return nombre.length() > 100 ? nombre.substring(0, 100) : nombre; }

    private static ResponseStatusException invalida() { return new ResponseStatusException(HttpStatus.BAD_REQUEST, MENSAJE_INVALIDA); }
}
