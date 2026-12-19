package com.miproyecto.backend.ubicacion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.ciudad.model.Ciudad;
import com.miproyecto.backend.ciudad.repository.CiudadRepository;
import com.miproyecto.backend.departamento.model.Departamento;
import com.miproyecto.backend.departamento.repository.DepartamentoRepository;
import com.miproyecto.backend.pais.model.Pais;
import com.miproyecto.backend.pais.repository.PaisRepository;
import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.*;
import com.miproyecto.backend.ubicacion.provider.UbicacionProvider;
import com.miproyecto.backend.ubicacion.service.UbicacionService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** RF-04 · RN-5: ubicación coherente y guardado híbrido. */
@ExtendWith(MockitoExtension.class)
class UbicacionServiceTest {
    @Mock UbicacionProvider provider;
    @Mock PaisRepository paisRepository;
    @Mock DepartamentoRepository departamentoRepository;
    @Mock CiudadRepository ciudadRepository;
    UbicacionService service;

    @BeforeEach void setup() {
        service = new UbicacionService(provider, paisRepository, departamentoRepository, ciudadRepository);
        lenient().when(provider.paises()).thenReturn(List.of(new PaisResponse("CO", "Colombia", "+57")));
        lenient().when(provider.departamentos("CO")).thenReturn(List.of(new DepartamentoResponse("SAN", "Santander"), new DepartamentoResponse("ANT", "Antioquia")));
        lenient().when(provider.ciudades("CO", "SAN")).thenReturn(List.of(new CiudadResponse(20768, "Bucaramanga")));
        lenient().when(provider.ciudades("CO", "ANT")).thenReturn(List.of(new CiudadResponse(20700, "Medellín")));
    }

    @Test void resolverCreaRegistrosLocalesLaPrimeraVez() {
        when(paisRepository.findByCodigoIsoIgnoreCase("CO")).thenReturn(Optional.empty());
        when(paisRepository.save(any())).thenAnswer(i -> { Pais p = i.getArgument(0); p.setPaisId(1L); return p; });
        when(departamentoRepository.findByPaisPaisIdAndCodigoIgnoreCase(1L, "SAN")).thenReturn(Optional.empty());
        when(departamentoRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(ciudadRepository.findByCodigoExterno(20768L)).thenReturn(Optional.empty());
        when(ciudadRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        Ciudad c = service.resolver(new UbicacionRequest("co", "san", 20768L));

        assertEquals("Bucaramanga", c.getNombre());
        assertEquals(20768L, c.getCodigoExterno());
        assertEquals("SAN", c.getDepartamento().getCodigo());
        assertEquals("CO", c.getDepartamento().getPais().getCodigoIso());
        assertEquals("+57", c.getDepartamento().getPais().getIndicativo());
    }

    @Test void resolverReutilizaCiudadExistente() {
        Pais p = new Pais(); p.setPaisId(1L); p.setCodigoIso("CO"); p.setIndicativo("+57");
        Departamento d = new Departamento(); d.setPais(p); d.setCodigo("SAN");
        Ciudad existente = new Ciudad(); existente.setDepartamento(d); existente.setCodigoExterno(20768L);
        when(paisRepository.findByCodigoIsoIgnoreCase("CO")).thenReturn(Optional.of(p));
        when(paisRepository.save(p)).thenReturn(p);
        when(departamentoRepository.findByPaisPaisIdAndCodigoIgnoreCase(1L, "SAN")).thenReturn(Optional.of(d));
        when(ciudadRepository.findByCodigoExterno(20768L)).thenReturn(Optional.of(existente));

        assertSame(existente, service.resolver(new UbicacionRequest("CO", "SAN", 20768L)));
        verify(ciudadRepository, never()).save(any());
        verify(departamentoRepository, never()).save(any());
    }

    @Test void reutilizaDepartamentoYCiudadQueYaExistianPorNombre() {
        Pais p = new Pais(); p.setPaisId(1L); p.setCodigoIso("CO"); p.setIndicativo("+57");
        Departamento viejo = new Departamento(); viejo.setDepartamentoId(7L); viejo.setPais(p); viejo.setNombre("Santander");
        Ciudad vieja = new Ciudad(); vieja.setDepartamento(viejo); vieja.setNombre("Bucaramanga");
        when(paisRepository.findByCodigoIsoIgnoreCase("CO")).thenReturn(Optional.of(p));
        when(paisRepository.save(p)).thenReturn(p);
        when(departamentoRepository.findByPaisPaisIdAndCodigoIgnoreCase(1L, "SAN")).thenReturn(Optional.empty());
        when(departamentoRepository.findFirstByPaisPaisIdAndNombreIgnoreCase(1L, "Santander")).thenReturn(Optional.of(viejo));
        when(departamentoRepository.save(viejo)).thenReturn(viejo);
        when(ciudadRepository.findByCodigoExterno(20768L)).thenReturn(Optional.empty());
        when(ciudadRepository.findFirstByDepartamentoDepartamentoIdAndNombreIgnoreCase(7L, "Bucaramanga")).thenReturn(Optional.of(vieja));
        when(ciudadRepository.save(vieja)).thenReturn(vieja);

        Ciudad c = service.resolver(new UbicacionRequest("CO", "SAN", 20768L));

        assertSame(vieja, c);
        assertEquals("SAN", viejo.getCodigo());          // se completa el código, sin insertar duplicados
        assertEquals(20768L, vieja.getCodigoExterno());
    }

    @Test void ciudadDeOtroDepartamentoEsRechazada() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.resolver(new UbicacionRequest("CO", "SAN", 20700L)));   // Medellín no es de Santander
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(paisRepository, departamentoRepository, ciudadRepository);
    }

    @Test void paisODepartamentoInexistenteEsRechazado() {
        assertThrows(ResponseStatusException.class, () -> service.resolver(new UbicacionRequest("XX", "SAN", 20768L)));
        assertThrows(ResponseStatusException.class, () -> service.resolver(new UbicacionRequest("CO", "ZZZ", 20768L)));
    }

    @Test void codigosMalFormadosNoLleganAlProveedor() {
        assertThrows(ResponseStatusException.class, () -> service.departamentos("C0L"));
        assertThrows(ResponseStatusException.class, () -> service.ciudades("CO", "../x"));
        verify(provider, never()).departamentos(any());
    }

    @Test void paisInactivoLocalmenteEsRechazado() {
        Pais inactivo = new Pais(); inactivo.setPaisId(1L); inactivo.setCodigoIso("CO"); inactivo.setEstado(Pais.Estado.INACTIVO);
        when(paisRepository.findByCodigoIsoIgnoreCase("CO")).thenReturn(Optional.of(inactivo));
        assertThrows(ResponseStatusException.class, () -> service.resolver(new UbicacionRequest("CO", "SAN", 20768L)));
    }
}
