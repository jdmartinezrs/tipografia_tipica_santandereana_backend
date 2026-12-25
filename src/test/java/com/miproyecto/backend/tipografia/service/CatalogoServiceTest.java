package com.miproyecto.backend.tipografia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

import com.miproyecto.backend.tipografia.dto.CatalogoListadoResponse;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.miproyecto.backend.tipografia.model.Estilo;

class CatalogoServiceTest {
    private final TipografiaRepository tipografias = org.mockito.Mockito.mock(TipografiaRepository.class);
    private final VarianteRepository variantes = org.mockito.Mockito.mock(VarianteRepository.class);
    private final CatalogoService service = new CatalogoService(tipografias, variantes,
            org.mockito.Mockito.mock(com.miproyecto.backend.tipografia.repository.FontFileRepository.class),
            org.mockito.Mockito.mock(com.miproyecto.backend.licencia.repository.LicenciaRepository.class));

    @Test void listaSoloLoQueDevuelveLaConsultaPublicadaYMapeaResultados() {
        var publicItem = row(1L, "Árbol", "arbol", Tipografia.Estado.PUBLICADA, "https://previews/arbol.webp");
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(publicItem), PageRequest.of(0, 12), 1));

        var result = service.listar((String) null, 0, 12);

        assertEquals(1, result.totalElements());
        assertEquals("https://previews/arbol.webp", result.items().get(0).previewUrl());
        assertEquals(3L, result.items().get(0).totalVariantes());
    }

    // RF-07 RN-1 y RN-3
    @Test void buscaSinTildesEscapaComodinesYLimitaA12PorPagina() {
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.eq("roboto\\_\\%"), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 12), 0));
        var result = service.listar("  Róboto_% ", 0, 90);
        assertEquals(12, result.size());
        assertEquals(0, result.totalPages());
        var pagina = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(tipografias).buscarCatalogo(org.mockito.ArgumentMatchers.eq("roboto\\_\\%"), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), pagina.capture());
        assertEquals(12, pagina.getValue().getPageSize());       // la base de datos nunca devuelve más de 12
    }

    // RF-07 RN-4 y RN-5
    @Test void combinaBusquedaYFiltros() {
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 12), 0));
        service.listar(new CatalogoService.Filtros("Árbol", 3L, 5L, new BigDecimal("10000"), new BigDecimal("50000")), 0, 12);
        verify(tipografias).buscarCatalogo(org.mockito.ArgumentMatchers.eq("arbol"), org.mockito.ArgumentMatchers.eq(3L),
                org.mockito.ArgumentMatchers.eq(5L), org.mockito.ArgumentMatchers.eq(new BigDecimal("10000")),
                org.mockito.ArgumentMatchers.eq(new BigDecimal("50000")), org.mockito.ArgumentMatchers.any());
    }

    @Test void rechazaRangoDePrecioInvalido() {
        for (var f : List.of(new CatalogoService.Filtros(null, null, null, new BigDecimal("-1"), null),
                new CatalogoService.Filtros(null, null, null, new BigDecimal("60000"), new BigDecimal("50000")))) {
            var ex = assertThrows(ResponseStatusException.class, () -> service.listar(f, 0, 12));
            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        }
        org.mockito.Mockito.verifyNoInteractions(tipografias);
    }

    @Test void rechazaPaginaOTamanoInvalidos() {
        assertThrows(ResponseStatusException.class, () -> service.listar((String) null, -1, 12));
        assertThrows(ResponseStatusException.class, () -> service.listar((String) null, 0, 0));
    }

    // RF-07 RN-6
    @Test void opcionesDeFiltros() {
        when(tipografias.categoriasDelCatalogo()).thenReturn(List.of(opcion(3L, "Display")));
        when(tipografias.artistasDelCatalogo()).thenReturn(List.of(opcion(5L, "Ana")));
        when(tipografias.rangoPrecioDelCatalogo()).thenReturn(new TipografiaRepository.RangoPrecio() {
            public BigDecimal getMinimo() { return new BigDecimal("9000"); }
            public BigDecimal getMaximo() { return new BigDecimal("45000"); }
        });
        var f = service.filtros();
        assertEquals("Display", f.categorias().get(0).nombre());
        assertEquals(5L, f.artistas().get(0).id());
        assertEquals(new BigDecimal("9000"), f.precioMin());
        assertEquals(new BigDecimal("45000"), f.precioMax());
    }

    @Test void itemConUnaVarianteConPreviewLaIncluyeYConservaTotalPages() {
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(row(8L, "Una", "una", Tipografia.Estado.PUBLICADA, "preview")),
                        PageRequest.of(0, 12), 25));
        when(variantes.findCatalogoListVariants(List.of(8L))).thenReturn(List.of(variante(8L, 81L, "Regular", (short) 400,
                Estilo.NORMAL, "preview-regular")));

        var result = service.listar((String) null, 0, 12);

        assertEquals(3, result.totalPages());
        assertEquals(1, result.items().get(0).variantes().size());
        assertEquals("Regular", result.items().get(0).variantes().get(0).peso());
        verify(variantes, times(1)).findCatalogoListVariants(List.of(8L));
    }

    @Test void variantesMultiplesOrdenadasYSinPreviewExcluidasEnUnaConsultaPorPagina() {
        var pageItems = List.of(
                row(8L, "Una", "una", Tipografia.Estado.PUBLICADA, "preview"),
                row(9L, "Dos", "dos", Tipografia.Estado.PUBLICADA, "preview-2"));
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(pageItems, PageRequest.of(0, 12), 2));
        when(variantes.findCatalogoListVariants(List.of(8L, 9L))).thenReturn(List.of(
                variante(8L, 81L, "Regular", (short) 400, Estilo.NORMAL, "regular"),
                variante(8L, 83L, "Regular", (short) 400, Estilo.ITALICA, "regular-italic"),
                variante(8L, 84L, "Light", (short) 300, Estilo.NORMAL, null),
                variante(8L, 82L, "Medium", (short) 500, Estilo.ITALICA, "medium-italic"),
                variante(9L, 91L, "Bold", (short) 700, Estilo.NORMAL, "bold")));

        var result = service.listar((String) null, 0, 12);

        var first = result.items().get(0).variantes();
        assertEquals(List.of("Regular:NORMAL", "Regular:ITALICA", "Medium:ITALICA"),
                first.stream().map(v -> v.peso() + ":" + v.estilo()).toList());
        assertEquals(1, result.items().get(1).variantes().size());
        verify(variantes, times(1)).findCatalogoListVariants(List.of(8L, 9L));
    }

    // RF-07 CA-3
    @Test void busquedaSinResultadosDevuelvePaginaVacia() {
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.eq("inexistente"), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 12), 0));
        assertEquals(0, service.listar("inexistente", 1, 12).items().size());
    }

    @Test void slugOcultoSeResuelveComoNoEncontradoSinConsultarVariantes() {
        when(tipografias.findBySlugAndEstado("oculta", Tipografia.Estado.PUBLICADA)).thenReturn(Optional.empty());
        var ex = assertThrows(ResponseStatusException.class, () -> service.detalle("oculta"));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    private TipografiaRepository.OpcionFiltro opcion(Long id, String nombre) {
        return new TipografiaRepository.OpcionFiltro() {
            public Long getId() { return id; }
            public String getNombre() { return nombre; }
        };
    }

    private TipografiaRepository.CatalogoListado row(Long id, String nombre, String slug, Tipografia.Estado estado, String preview) {
        return new TipografiaRepository.CatalogoListado() {
            public Long getId() { return id; }
            public String getNombre() { return nombre; }
            public String getSlug() { return slug; }
            public Long getArtistaId() { return 9L; }
            public String getArtista() { return "Artista"; }
            public String getCategoria() { return "Sans"; }
            public BigDecimal getPrecioDesde() { return new BigDecimal("10.00"); }
            public String getPreviewUrl() { return preview; }
            public Long getTotalVariantes() { return 3L; }
        };
    }

    private VarianteRepository.CatalogoVarianteListado variante(Long tipografiaId, Long id, String peso,
            Short grosor, Estilo estilo, String previewUrl) {
        return new VarianteRepository.CatalogoVarianteListado() {
            public Long getTipografiaId() { return tipografiaId; }
            public Long getId() { return id; }
            public String getPeso() { return peso; }
            public Short getGrosor() { return grosor; }
            public Estilo getEstilo() { return estilo; }
            public String getPreviewUrl() { return previewUrl; }
        };
    }
}
