package com.miproyecto.backend.tipografia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.artista.repository.ArtistaRepository;
import com.miproyecto.backend.categoria.model.Categoria;
import com.miproyecto.backend.categoria.repository.CategoriaRepository;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminCreateRequest;
import com.miproyecto.backend.tipografia.model.FontFile;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

class TipografiaAdminServiceTest {
    private final ArtistaRepository artistas = org.mockito.Mockito.mock(ArtistaRepository.class);
    private final CategoriaRepository categorias = org.mockito.Mockito.mock(CategoriaRepository.class);
    private final TipografiaRepository tipografias = org.mockito.Mockito.mock(TipografiaRepository.class);
    private final VarianteRepository variantes = org.mockito.Mockito.mock(VarianteRepository.class);
    private final FontFileRepository files = org.mockito.Mockito.mock(FontFileRepository.class);
    private final TipografiaAdminService service = new TipografiaAdminService(artistas, categorias, tipografias,
            variantes, files, new SlugGenerator());

    private Artista artista;
    private Categoria categoria;
    private Tipografia persisted;

    @BeforeEach void setup() {
        artista = new Artista("Artista");
        artista.setArtistaId(1L);
        artista.setEstado(Artista.Estado.ACTIVO);
        categoria = new Categoria("Sans");
        categoria.setCategoriaId(2L);
        categoria.setEstado(Categoria.Estado.ACTIVA);
        when(artistas.findById(1L)).thenReturn(Optional.of(artista));
        when(categorias.findById(2L)).thenReturn(Optional.of(categoria));
    }

    @Test void createSucceedsHiddenWithZeroVersion() {
        when(tipografias.existsBySlug("roboto-condensed")).thenReturn(false);
        when(tipografias.saveAndFlush(any(Tipografia.class))).thenAnswer(call -> {
            Tipografia value = call.getArgument(0);
            value.setTipografiaId(10L);
            persisted = value;
            return value;
        });

        var result = service.crear(createRequest("Roboto Condensed", 1L, 2L));

        assertEquals(10L, result.id());
        assertEquals("roboto-condensed", result.slug());
        assertEquals(Tipografia.Estado.OCULTA, result.estado());
        assertEquals(0, persisted.getVersion());
    }

    @Test void duplicateSlugReturnsConflict() {
        when(tipografias.existsBySlug("roboto")).thenReturn(true);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.crear(createRequest("Roboto", 1L, 2L)));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(tipografias, never()).save(any());
    }

    @Test void uniqueSlugRaceReturnsConflict() {
        when(tipografias.existsBySlug("roboto")).thenReturn(false);
        when(tipografias.saveAndFlush(any(Tipografia.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate slug"));
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.crear(createRequest("Roboto", 1L, 2L)));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertEquals("Ya existe una tipografía con el slug roboto", exception.getReason());
    }

    @Test void missingArtistReturnsNotFound() {
        when(artistas.findById(1L)).thenReturn(Optional.empty());
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.crear(createRequest("Roboto", 1L, 2L)));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test void missingCategoryReturnsNotFound() {
        when(categorias.findById(2L)).thenReturn(Optional.empty());
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.crear(createRequest("Roboto", 1L, 2L)));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test void publishingWithoutAvailableFilesReturnsSpecificConflict() {
        Tipografia tipografia = tipografia();
        when(tipografias.findById(3L)).thenReturn(Optional.of(tipografia));
        when(files.existsByVariante_Tipografia_TipografiaIdAndEstado(3L, FontFile.Estado.DISPONIBLE)).thenReturn(false);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.cambiarEstado(3L, Tipografia.Estado.PUBLICADA));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertEquals("Sin archivos disponibles", exception.getReason());
        verify(variantes, never()).existsByTipografia_TipografiaIdAndPreviewUrlIsNotNull(3L);
    }

    @Test void publishingWithoutPreviewReturnsSpecificConflict() {
        when(tipografias.findById(3L)).thenReturn(Optional.of(tipografia()));
        when(files.existsByVariante_Tipografia_TipografiaIdAndEstado(3L, FontFile.Estado.DISPONIBLE)).thenReturn(true);
        when(variantes.existsByTipografia_TipografiaIdAndPreviewUrlIsNotNull(3L)).thenReturn(false);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.cambiarEstado(3L, Tipografia.Estado.PUBLICADA));
        assertEquals("Sin vista previa: falló la generación del preview", exception.getReason());
    }

    @Test void publishingSucceedsWhenFilesAndPreviewExist() {
        Tipografia tipografia = tipografia();
        when(tipografias.findById(3L)).thenReturn(Optional.of(tipografia));
        when(files.existsByVariante_Tipografia_TipografiaIdAndEstado(3L, FontFile.Estado.DISPONIBLE)).thenReturn(true);
        when(variantes.existsByTipografia_TipografiaIdAndPreviewUrlIsNotNull(3L)).thenReturn(true);
        when(tipografias.save(tipografia)).thenReturn(tipografia);

        var result = service.cambiarEstado(3L, Tipografia.Estado.PUBLICADA);

        assertEquals(Tipografia.Estado.PUBLICADA, result.estado());
        assertNotNull(tipografia.getFechaActualizacion());
        verify(tipografias).save(tipografia);
    }

    @Test void hidingAlwaysSucceedsWithoutCheckingFiles() {
        Tipografia tipografia = tipografia();
        when(tipografias.findById(3L)).thenReturn(Optional.of(tipografia));
        when(tipografias.save(tipografia)).thenReturn(tipografia);

        var result = service.cambiarEstado(3L, Tipografia.Estado.OCULTA);

        assertEquals(Tipografia.Estado.OCULTA, result.estado());
        verify(files, never()).existsByVariante_Tipografia_TipografiaIdAndEstado(any(), any());
    }

    private Tipografia tipografia() {
        Tipografia result = new Tipografia();
        result.setTipografiaId(3L);
        result.setNombre("Roboto");
        result.setSlug("roboto");
        result.setEstado(Tipografia.Estado.OCULTA);
        return result;
    }

    private TipografiaAdminCreateRequest createRequest(String nombre, Long artistaId, Long categoriaId) {
        return new TipografiaAdminCreateRequest(nombre, null, artistaId, categoriaId, null);
    }

}
