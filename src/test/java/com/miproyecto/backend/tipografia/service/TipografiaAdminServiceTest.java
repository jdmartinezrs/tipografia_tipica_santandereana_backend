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
import com.miproyecto.backend.tipografia.dto.TipografiaGratuitaRequest;
import com.miproyecto.backend.tipografia.dto.TipografiaPreciosRequest;
import java.math.BigDecimal;
import com.miproyecto.backend.tipografia.dto.TipografiaAdminListadoResponse;
import com.miproyecto.backend.tipografia.model.FontFile;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.model.Variante;
import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.peso.model.Peso;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.PageImpl;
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

    // Fuentes gratuitas RN-4
    @Test void aFreeFontIsCreatedWithoutFamilyPrice() {
        when(tipografias.saveAndFlush(any(Tipografia.class))).thenAnswer(call -> persisted = call.getArgument(0));
        service.crear(new TipografiaAdminCreateRequest("Roboto", null, 1L, 2L, new BigDecimal("50"), true));
        assertEquals(true, persisted.isGratuita());
        assertEquals(null, persisted.getPrecioFamilia());
        service.crear(new TipografiaAdminCreateRequest("Lato", null, 1L, 2L, new BigDecimal("50"), null));
        assertEquals(false, persisted.isGratuita());
        assertEquals(new BigDecimal("50"), persisted.getPrecioFamilia());
    }

    // Fuentes gratuitas RN-5
    @Test void theFreeMarkKeepsPricesAndRemovingItRequiresThem() {
        Tipografia font = tipografia();
        font.setArtista(artista);
        font.setCategoria(categoria);
        font.setPrecioFamilia(new BigDecimal("50"));
        Variante priced = new Variante(), unpriced = new Variante();
        priced.setPrecio(new BigDecimal("30"));
        when(tipografias.findById(3L)).thenReturn(Optional.of(font));
        when(variantes.findAllByTipografia_TipografiaId(3L)).thenReturn(java.util.List.of(priced, unpriced));

        assertEquals(true, service.cambiarGratuita(3L, new TipografiaGratuitaRequest(true, new BigDecimal("9"), null)).gratuita());
        assertEquals(new BigDecimal("30"), priced.getPrecio());
        assertEquals(null, unpriced.getPrecio());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.cambiarGratuita(3L, new TipografiaGratuitaRequest(false, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals(true, font.isGratuita());

        assertEquals(false, service.cambiarGratuita(3L, new TipografiaGratuitaRequest(false, new BigDecimal("20"), null)).gratuita());
        assertEquals(new BigDecimal("30"), priced.getPrecio());
        assertEquals(new BigDecimal("20"), unpriced.getPrecio());
        assertEquals(new BigDecimal("50"), font.getPrecioFamilia());
    }

    // Precios de una fuente RN-1 a RN-4
    @Test void pricesChangeAllOrNothingAndOnlyForPaidFonts() {
        Tipografia font = tipografia();
        font.setArtista(artista);
        font.setCategoria(categoria);
        font.setPrecioFamilia(new BigDecimal("50"));
        Variante regular = new Variante(), bold = new Variante();
        org.springframework.test.util.ReflectionTestUtils.setField(regular, "varianteId", 11L);
        org.springframework.test.util.ReflectionTestUtils.setField(bold, "varianteId", 12L);
        regular.setPrecio(new BigDecimal("30"));
        bold.setPrecio(new BigDecimal("40"));
        when(tipografias.findById(3L)).thenReturn(Optional.of(font));
        when(variantes.findAllByTipografia_TipografiaId(3L)).thenReturn(List.of(regular, bold));

        var ajeno = new TipografiaPreciosRequest(List.of(precio(11L, "60"), precio(99L, "1")), null);
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> service.cambiarPrecios(3L, ajeno)).getStatusCode());
        assertEquals(new BigDecimal("30"), regular.getPrecio());
        assertEquals(new BigDecimal("50"), font.getPrecioFamilia());

        // RN-7 · 40 es el precio guardado de Bold, que no viene en la petición
        var familiaBarata = new TipografiaPreciosRequest(List.of(precio(11L, "20")), new BigDecimal("39"));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> service.cambiarPrecios(3L, familiaBarata)).getStatusCode());
        assertEquals(new BigDecimal("30"), regular.getPrecio());
        service.cambiarPrecios(3L, new TipografiaPreciosRequest(List.of(), new BigDecimal("40")));
        assertEquals(new BigDecimal("40"), font.getPrecioFamilia());

        service.cambiarPrecios(3L, new TipografiaPreciosRequest(List.of(precio(11L, "60")), null));
        assertEquals(new BigDecimal("60"), regular.getPrecio());
        assertEquals(new BigDecimal("40"), bold.getPrecio());
        assertEquals(null, font.getPrecioFamilia());

        font.setGratuita(true);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.cambiarPrecios(3L, new TipografiaPreciosRequest(List.of(precio(11L, "5")), null))).getStatusCode());
        assertEquals(new BigDecimal("60"), regular.getPrecio());
    }

    private static TipografiaPreciosRequest.Peso precio(Long id, String valor) {
        return new TipografiaPreciosRequest.Peso(id, new BigDecimal(valor));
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

    @Test void listingNormalizesSearchEscapesWildcardsAndCapsPageSize() {
        when(tipografias.buscarAdmin(org.mockito.ArgumentMatchers.eq("roboto\\_\\%"), any()))
                .thenReturn(new PageImpl<>(List.of(), org.springframework.data.domain.PageRequest.of(0, 50), 0));
        var result = service.listar("  Róboto_%  ", 0, 80);
        assertEquals(50, result.size());
        verify(tipografias).buscarAdmin(org.mockito.ArgumentMatchers.eq("roboto\\_\\%"), any());
    }

    @Test void listingBlankSearchUsesNoFilter() {
        when(tipografias.buscarAdmin(org.mockito.ArgumentMatchers.isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(), org.springframework.data.domain.PageRequest.of(0, 10), 0));
        assertEquals(0, service.listar("   ", 0, 10).totalElements());
        verify(tipografias).buscarAdmin(org.mockito.ArgumentMatchers.isNull(), any());
    }

    @Test void listingReturnsBothTypographyStatesAndPaginationMetadata() {
        var hidden = new com.miproyecto.backend.tipografia.repository.TipografiaRepository.AdminListado() {
            public Long getId() { return 1L; }
            public String getNombre() { return "Familia Ágil"; }
            public String getSlug() { return "familia-agil"; }
            public String getArtista() { return "Artista"; }
            public String getCategoria() { return "Sans"; }
            public Tipografia.Estado getEstado() { return Tipografia.Estado.OCULTA; }
            public Long getTotalVariantes() { return 2L; }
        };
        var published = new com.miproyecto.backend.tipografia.repository.TipografiaRepository.AdminListado() {
            public Long getId() { return 2L; }
            public String getNombre() { return "Otra Familia"; }
            public String getSlug() { return "otra-familia"; }
            public String getArtista() { return "Artista"; }
            public String getCategoria() { return "Serif"; }
            public Tipografia.Estado getEstado() { return Tipografia.Estado.PUBLICADA; }
            public Long getTotalVariantes() { return 1L; }
        };
        when(tipografias.buscarAdmin(org.mockito.ArgumentMatchers.eq("agil"), any()))
                .thenReturn(new PageImpl<>(List.of(hidden, published), org.springframework.data.domain.PageRequest.of(1, 2), 4));
        var result = service.listar(" ÁGIL ", 1, 2);
        assertEquals(1, result.page());
        assertEquals(2, result.size());
        assertEquals(4, result.totalElements());
        assertEquals(2, result.totalPages());
        assertEquals(List.of(Tipografia.Estado.OCULTA, Tipografia.Estado.PUBLICADA),
                result.items().stream().map(TipografiaAdminListadoResponse.Item::estado).toList());
    }

    @Test void listingNoResultsReturnsEmptyPage() {
        when(tipografias.buscarAdmin(org.mockito.ArgumentMatchers.eq("sin coincidencia"), any()))
                .thenReturn(new PageImpl<>(List.of(), org.springframework.data.domain.PageRequest.of(0, 10), 0));
        assertEquals(0, service.listar("sin coincidencia", 0, 10).items().size());
    }

    @Test void detailReturnsNotFoundWhenTypographyDoesNotExist() {
        when(tipografias.findById(99L)).thenReturn(Optional.empty());
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> service.detalle(99L));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test void detailMapsMultipleVariantsWithoutExposingStorageInformation() {
        Tipografia font = tipografia();
        font.setArtista(artista);
        font.setCategoria(categoria);
        font.setDescripcion("Descripción");
        Peso regular = new Peso("Regular");
        regular.setGrosor((short) 400);
        Peso bold = new Peso("Bold");
        bold.setGrosor((short) 700);
        Variante first = new Variante();
        first.setVarianteId(11L);
        first.setTipografia(font);
        first.setPeso(regular);
        first.setEstilo(Estilo.NORMAL);
        first.setPreviewUrl("preview");
        Variante second = new Variante();
        second.setVarianteId(12L);
        second.setTipografia(font);
        second.setPeso(bold);
        second.setEstilo(Estilo.ITALICA);
        when(tipografias.findById(3L)).thenReturn(Optional.of(font));
        when(variantes.findAdminDetailByTipografiaId(3L)).thenReturn(List.of(first, second));

        var result = service.detalle(3L);

        assertEquals(2, result.variantes().size());
        assertEquals("Regular", result.variantes().get(0).peso());
        assertEquals((short) 700, result.variantes().get(1).grosor());
        assertEquals(true, result.variantes().get(0).tienePreview());
        assertEquals(List.of(), result.variantes().get(1).formatos());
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
        return new TipografiaAdminCreateRequest(nombre, null, artistaId, categoriaId, null, null);
    }

}
