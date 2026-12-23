package com.miproyecto.backend.tipografia.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.categoria.model.Categoria;
import com.miproyecto.backend.licencia.model.Licencia;
import com.miproyecto.backend.licencia.repository.LicenciaRepository;
import com.miproyecto.backend.peso.model.Peso;
import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.model.Variante;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import com.miproyecto.backend.tipografia.repository.VarianteRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** RF-09 · Detalle de fuente y opciones comerciales. */
class CatalogoDetalleTest {
    private final TipografiaRepository tipografias = mock(TipografiaRepository.class);
    private final VarianteRepository variantes = mock(VarianteRepository.class);
    private final FontFileRepository archivos = mock(FontFileRepository.class);
    private final LicenciaRepository licencias = mock(LicenciaRepository.class);
    private final CatalogoService service = new CatalogoService(tipografias, variantes, archivos, licencias);
    private final Tipografia fuente = mock(Tipografia.class);
    private final Artista artista = new Artista("Roda Bole");
    private final Categoria categoria = new Categoria("Display");

    @BeforeEach void setup() {
        artista.setPais("Colombia");
        artista.setBiografia("Diseña letras.");
        categoria.setEstado(Categoria.Estado.ACTIVA);
        when(fuente.getTipografiaId()).thenReturn(1L);
        when(fuente.getDescripcion()).thenReturn("Descripción editorial completa.");
        when(fuente.getArtista()).thenReturn(artista);
        when(fuente.getCategoria()).thenReturn(categoria);
        when(tipografias.findBySlugAndEstado("londrina", Tipografia.Estado.PUBLICADA)).thenReturn(Optional.of(fuente));
    }

    // CA-1
    @Test void devuelveDescripcionArtistaYCategoria() {
        pesos(variante(10, 400, Estilo.NORMAL, "30"));
        var d = service.detalle("londrina");
        assertEquals("Descripción editorial completa.", d.descripcion());
        assertEquals("Display", d.categoria());
        assertEquals("Roda Bole", d.artistaInfo().nombre());
        assertEquals("Colombia", d.artistaInfo().pais());
        assertEquals("Diseña letras.", d.artistaInfo().biografia());
    }

    // RN-1
    @Test void conArtistaOCategoriaInactivosResponde404() {
        artista.setEstado(Artista.Estado.INACTIVO);
        assertNoEncontrada();
        artista.setEstado(Artista.Estado.ACTIVO);
        categoria.setEstado(Categoria.Estado.INACTIVA);
        assertNoEncontrada();
    }

    // CA-2 · RN-2
    @Test void listaSoloPesosConArchivoOrdenadosYConFormatos() {
        Variante negrita = variante(11, 700, Estilo.NORMAL, "25");
        Variante cursiva = variante(12, 400, Estilo.ITALICA, "20");
        Variante regular = variante(13, 400, Estilo.NORMAL, "30");
        Variante sinArchivo = variante(14, 300, Estilo.NORMAL, "99");
        when(variantes.findCatalogoDetailByTipografiaId(1L)).thenReturn(List.of(sinArchivo, cursiva, negrita, regular));
        when(archivos.findAllByVariante_VarianteIdInAndEstado(any(), eq(FontFile.Estado.DISPONIBLE))).thenReturn(List.of(
                archivo(regular, FontFile.Formato.TTF), archivo(regular, FontFile.Formato.WOFF2),
                archivo(cursiva, FontFile.Formato.OTF), archivo(negrita, FontFile.Formato.TTF)));
        when(fuente.getPrecioFamilia()).thenReturn(new BigDecimal("50"));
        var d = service.detalle("londrina");
        assertEquals(List.of(13L, 12L, 11L), d.variantes().stream().map(v -> v.id()).toList());
        assertEquals(List.of("WOFF2", "TTF"), d.variantes().get(0).formatos());
        assertEquals(new BigDecimal("75"), d.familia().sumaPesos());
    }

    // RN-5 · el caso del diseño: $50 en vez de $75
    @Test void calculaElAhorroDeLaFamiliaRedondeandoHaciaAbajo() {
        pesos(variante(10, 300, Estilo.NORMAL, "30"), variante(11, 400, Estilo.NORMAL, "25"), variante(12, 700, Estilo.NORMAL, "20"));
        when(fuente.getPrecioFamilia()).thenReturn(new BigDecimal("50"));
        var f = service.detalle("londrina").familia();
        assertEquals(new BigDecimal("25"), f.ahorro());
        assertEquals(33, f.porcentajeAhorro());
        when(fuente.getPrecioFamilia()).thenReturn(new BigDecimal("25"));
        assertEquals(66, service.detalle("londrina").familia().porcentajeAhorro());
    }

    // RN-6
    @Test void siLaFamiliaNoEsMasBarataElAhorroEsCero() {
        pesos(variante(10, 400, Estilo.NORMAL, "30"), variante(11, 700, Estilo.NORMAL, "30"));
        when(fuente.getPrecioFamilia()).thenReturn(new BigDecimal("80"));
        var f = service.detalle("londrina").familia();
        assertEquals(0, f.ahorro().signum());
        assertEquals(0, f.porcentajeAhorro());
    }

    // RN-3 y RN-5
    @Test void conUnSoloPesoOSinPrecioDeFamiliaNoHayOferta() {
        when(fuente.getPrecioFamilia()).thenReturn(new BigDecimal("50"));
        pesos(variante(10, 400, Estilo.NORMAL, "18"));
        assertNull(service.detalle("londrina").familia());
        when(fuente.getPrecioFamilia()).thenReturn(null);
        pesos(variante(10, 400, Estilo.NORMAL, "18"), variante(11, 700, Estilo.NORMAL, "18"));
        assertNull(service.detalle("londrina").familia());
    }

    @Test void sinPesosNoFalla() {
        var d = service.detalle("londrina");
        assertTrue(d.variantes().isEmpty());
        assertNull(d.familia());
    }

    // CA-2 · RN-7
    @Test void devuelveLasLicenciasActivas() {
        Licencia l = new Licencia();
        l.setLicenciaId(2L);
        l.setTipo(Licencia.Tipo.COMERCIAL);
        l.setDescripcion("Uso comercial");
        l.setPrecioExtra(new BigDecimal("15"));
        when(licencias.findAllByEstadoOrderByPrecioExtraAscLicenciaIdAsc(Licencia.Estado.ACTIVA)).thenReturn(List.of(l));
        var opcion = service.detalle("londrina").licencias().get(0);
        assertEquals("COMERCIAL", opcion.tipo());
        assertEquals("Uso comercial", opcion.descripcion());
        assertEquals(new BigDecimal("15"), opcion.precioExtra());
    }

    private void assertNoEncontrada() {
        var ex = assertThrows(ResponseStatusException.class, () -> service.detalle("londrina"));
        assertEquals(404, ex.getStatusCode().value());
    }

    private void pesos(Variante... vs) {
        List<FontFile> files = Stream.of(vs).map(v -> archivo(v, FontFile.Formato.TTF)).toList();
        when(variantes.findCatalogoDetailByTipografiaId(1L)).thenReturn(List.of(vs));
        when(archivos.findAllByVariante_VarianteIdInAndEstado(any(), eq(FontFile.Estado.DISPONIBLE))).thenReturn(files);
    }

    private static Variante variante(long id, int grosor, Estilo estilo, String precio) {
        Peso peso = mock(Peso.class);
        when(peso.getGrosor()).thenReturn((short) grosor);
        when(peso.getNombre()).thenReturn("Peso " + grosor);
        Variante v = new Variante();
        v.setVarianteId(id);
        v.setPeso(peso);
        v.setEstilo(estilo);
        v.setPrecio(new BigDecimal(precio));
        return v;
    }

    private static FontFile archivo(Variante v, FontFile.Formato formato) {
        FontFile f = new FontFile();
        f.setVariante(v);
        f.setFormato(formato);
        return f;
    }
}
