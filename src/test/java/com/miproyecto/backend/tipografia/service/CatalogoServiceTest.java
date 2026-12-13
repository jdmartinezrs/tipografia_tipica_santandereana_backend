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
    private final CatalogoService service = new CatalogoService(tipografias, variantes);

    @Test void listaSoloLoQueDevuelveLaConsultaPublicadaYMapeaResultados() {
        var publicItem = row(1L, "Árbol", "arbol", Tipografia.Estado.PUBLICADA, "https://previews/arbol.webp");
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(publicItem), PageRequest.of(0, 12), 1));

        var result = service.listar(null, 0, 12);

        assertEquals(1, result.totalElements());
        assertEquals("https://previews/arbol.webp", result.items().get(0).previewUrl());
        assertEquals(3L, result.items().get(0).totalVariantes());
    }

    @Test void buscaTrimEscapaComodinesYPoneLimiteAlSize() {
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.eq("róboto\\_\\%"), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 50), 0));
        var result = service.listar("  Róboto_% ", 0, 90);
        assertEquals(50, result.size());
        assertEquals(0, result.totalPages());
        verify(tipografias).buscarCatalogo(org.mockito.ArgumentMatchers.eq("róboto\\_\\%"), org.mockito.ArgumentMatchers.any());
    }

    @Test void itemConUnaVarianteConPreviewLaIncluyeYConservaTotalPages() {
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(row(8L, "Una", "una", Tipografia.Estado.PUBLICADA, "preview")),
                        PageRequest.of(0, 12), 25));
        when(variantes.findCatalogoListVariants(List.of(8L))).thenReturn(List.of(variante(8L, 81L, "Regular", (short) 400,
                Estilo.NORMAL, "preview-regular")));

        var result = service.listar(null, 0, 12);

        assertEquals(3, result.totalPages());
        assertEquals(1, result.items().get(0).variantes().size());
        assertEquals("Regular", result.items().get(0).variantes().get(0).peso());
        verify(variantes, times(1)).findCatalogoListVariants(List.of(8L));
    }

    @Test void variantesMultiplesOrdenadasYSinPreviewExcluidasEnUnaConsultaPorPagina() {
        var pageItems = List.of(
                row(8L, "Una", "una", Tipografia.Estado.PUBLICADA, "preview"),
                row(9L, "Dos", "dos", Tipografia.Estado.PUBLICADA, "preview-2"));
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(pageItems, PageRequest.of(0, 12), 2));
        when(variantes.findCatalogoListVariants(List.of(8L, 9L))).thenReturn(List.of(
                variante(8L, 81L, "Regular", (short) 400, Estilo.NORMAL, "regular"),
                variante(8L, 83L, "Regular", (short) 400, Estilo.ITALICA, "regular-italic"),
                variante(8L, 84L, "Light", (short) 300, Estilo.NORMAL, null),
                variante(8L, 82L, "Medium", (short) 500, Estilo.ITALICA, "medium-italic"),
                variante(9L, 91L, "Bold", (short) 700, Estilo.NORMAL, "bold")));

        var result = service.listar(null, 0, 12);

        var first = result.items().get(0).variantes();
        assertEquals(List.of("Regular:NORMAL", "Regular:ITALICA", "Medium:ITALICA"),
                first.stream().map(v -> v.peso() + ":" + v.estilo()).toList());
        assertEquals(1, result.items().get(1).variantes().size());
        verify(variantes, times(1)).findCatalogoListVariants(List.of(8L, 9L));
    }

    @Test void busquedaSinResultadosDevuelvePaginaVacia() {
        when(tipografias.buscarCatalogo(org.mockito.ArgumentMatchers.eq("inexistente"), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 12), 0));
        assertEquals(0, service.listar("inexistente", 1, 12).items().size());
    }

    @Test void slugOcultoSeResuelveComoNoEncontradoSinConsultarVariantes() {
        when(tipografias.findBySlugAndEstado("oculta", Tipografia.Estado.PUBLICADA)).thenReturn(Optional.empty());
        var ex = assertThrows(ResponseStatusException.class, () -> service.detalle("oculta"));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    private TipografiaRepository.CatalogoListado row(Long id, String nombre, String slug, Tipografia.Estado estado, String preview) {
        return new TipografiaRepository.CatalogoListado() {
            public Long getId() { return id; }
            public String getNombre() { return nombre; }
            public String getSlug() { return slug; }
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
