package com.miproyecto.backend.artista.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.artista.repository.ArtistaRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** RF-10 · Perfil público (docs/specs/RF-10-perfil-artista.md). */
class ArtistaServiceTest {
    private final ArtistaRepository repository = mock(ArtistaRepository.class);
    private final ArtistaService service = new ArtistaService(repository, mock(TipografiaRepository.class));

    // CA-1, RN-2
    @Test void perfilDeUnArtistaActivo() {
        Artista a = new Artista("Roda Bole"); a.setArtistaId(7L); a.setPais("Colombia"); a.setBiografia("Diseña letras."); a.setFotoUrl("https://cdn/a.jpg");
        when(repository.findByArtistaIdAndEstado(7L, Artista.Estado.ACTIVO)).thenReturn(Optional.of(a));
        var r = service.perfil(7L);
        assertEquals("Roda Bole", r.nombre());
        assertEquals("Colombia", r.pais());
        assertEquals("Diseña letras.", r.biografia());
        assertEquals("https://cdn/a.jpg", r.fotoUrl());
    }

    // RN-1
    @Test void unArtistaInactivoOInexistenteDevuelve404() {
        when(repository.findByArtistaIdAndEstado(8L, Artista.Estado.ACTIVO)).thenReturn(Optional.empty());
        var ex = assertThrows(ResponseStatusException.class, () -> service.perfil(8L));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertEquals("No encontramos este artista", ex.getReason());
    }

    // RN-11
    @Test void lasLecturasPublicasSoloUsanArtistasActivos() {
        when(repository.findAllByEstadoOrderByNombreAsc(Artista.Estado.ACTIVO)).thenReturn(List.of());
        assertTrue(service.listarTodos().isEmpty());
        verify(repository, never()).findAll();
        assertThrows(ResponseStatusException.class, () -> service.obtenerPorId(8L));
        verify(repository, never()).findById(8L);
    }
}
