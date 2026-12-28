package com.miproyecto.backend.descarga;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.compra.model.Compra;
import com.miproyecto.backend.compra.model.DetalleCompra;
import com.miproyecto.backend.compra.repository.DetalleCompraRepository;
import com.miproyecto.backend.descarga.dto.MisFuentesResponse;
import com.miproyecto.backend.descarga.model.Descarga;
import com.miproyecto.backend.descarga.repository.DescargaRepository;
import com.miproyecto.backend.descarga.service.BibliotecaService;
import com.miproyecto.backend.licencia.model.Licencia;
import com.miproyecto.backend.peso.model.Peso;
import com.miproyecto.backend.tipografia.model.*;
import com.miproyecto.backend.tipografia.repository.FontFileRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** RF-23 a RF-25 (docs/specs/RF-23-25-mis-fuentes.md). */
class BibliotecaServiceTest {
    private final DetalleCompraRepository detalles = mock(DetalleCompraRepository.class);
    private final FontFileRepository archivos = mock(FontFileRepository.class);
    private final DescargaRepository descargas = mock(DescargaRepository.class);
    private final BibliotecaService service = new BibliotecaService(detalles, archivos, descargas);
    private final Tipografia slab = new Tipografia();
    private final Compra compra = new Compra();
    private final DetalleCompra familia = new DetalleCompra();
    private final List<FontFile> todos = new ArrayList<>();
    private Variante bold, italica, nueva;

    @BeforeEach void setup() {
        slab.setTipografiaId(5L); slab.setNombre("Roboto Slab"); slab.setSlug("roboto-slab"); slab.setEstado(Tipografia.Estado.PUBLICADA);
        Artista artista = new Artista();
        artista.setNombre("Ana");
        slab.setArtista(artista);
        bold = peso(2, "Bold", 700, Estilo.NORMAL); italica = peso(1, "Regular", 400, Estilo.ITALICA); nueva = peso(3, "Black", 900, Estilo.NORMAL);
        archivo(20, bold, FontFile.Formato.TTF); archivo(21, bold, FontFile.Formato.WOFF2); archivo(10, italica, FontFile.Formato.TTF); archivo(30, nueva, FontFile.Formato.TTF);
        compra.setCompraId(1L); compra.setTotal(new BigDecimal("80")); compra.setEstado(Compra.Estado.PAGADA);
        Licencia web = new Licencia();
        web.setTipo(Licencia.Tipo.WEB);
        familia.setDetalleId(7L); familia.setCompra(compra); familia.setTipografia(slab); familia.setEsFamilia(true); familia.setLicencia(web);
        familia.setSubtotal(new BigDecimal("80")); familia.setDescuento(new BigDecimal("20"));
        familia.getPesos().addAll(List.of(bold, italica));
        when(detalles.pagados("ana")).thenReturn(List.of(familia));
        when(detalles.findById(7L)).thenReturn(Optional.of(familia));
        when(detalles.findByDetalleIdAndCompra_Usuario_UsernameIgnoreCase(7L, "ana")).thenReturn(Optional.of(familia));
        when(archivos.findAllByVariante_Tipografia_TipografiaIdIn(any())).thenReturn(todos);
        when(archivos.findAllByVariante_VarianteIdIn(any())).thenAnswer(x -> todos.stream()
                .filter(f -> x.<java.util.Collection<Long>>getArgument(0).contains(f.getVariante().getVarianteId())).toList());
    }

    // RF-23 CA-1 y RF-24 CA-2
    @Test void muestraLoCompradoYAvisaDeLosPesosNuevos() {
        MisFuentesResponse.Fuente f = service.ver("ana").get(0).fuentes().get(0);
        assertEquals("WEB", f.licencia());
        assertEquals(new BigDecimal("100"), f.subtotal());
        assertEquals(List.of("Regular", "Bold"), f.pesos().stream().map(MisFuentesResponse.Peso::peso).toList());
        assertEquals(1, f.pesosNuevos());
        assertEquals("roboto-slab-Regular-Italica.ttf", f.pesos().get(0).archivos().get(0).nombre());
        assertEquals(2, f.pesos().get(1).archivos().size());
        slab.setEstado(Tipografia.Estado.OCULTA);                                                  // RN-8: sigue en la biblioteca, sin invitar a comprar
        f = service.ver("ana").get(0).fuentes().get(0);
        assertFalse(f.enCatalogo());
        assertEquals(0, f.pesosNuevos());
        assertEquals(2, f.pesos().size());
    }

    @Test void unPesoNuevoCompradoAparteYaNoSeAnuncia() {
        DetalleCompra suelto = new DetalleCompra();
        suelto.setDetalleId(8L); suelto.setCompra(compra); suelto.setTipografia(slab); suelto.setLicencia(familia.getLicencia()); suelto.setSubtotal(BigDecimal.TEN);
        suelto.getPesos().add(nueva);
        when(detalles.pagados("ana")).thenReturn(List.of(familia, suelto));
        MisFuentesResponse c = service.ver("ana").get(0);
        assertEquals(List.of(0, 0), c.fuentes().stream().map(MisFuentesResponse.Fuente::pesosNuevos).toList());
    }

    // RF-24 CA-2, RN-3 y RN-5
    @Test void laFamiliaSoloAutorizaSusPesosHistoricos() {
        assertEquals(List.of(20L, 21L, 10L), service.autorizar("ana", 7L, null).archivos().stream().map(BibliotecaService.Permitido::id).toList());
        assertEquals("k21", service.autorizar("ana", 7L, 21L).archivos().get(0).clave());
        assertError(403, () -> service.autorizar("ana", 7L, 30L));
        assertError(403, () -> service.autorizar("ana", 7L, 999L));
    }

    // RF-24 CA-1 y RN-4
    @Test void sinPagoConfirmadoODeOtroClienteNoHayDescarga() {
        for (Compra.Estado e : List.of(Compra.Estado.PENDIENTE, Compra.Estado.FALLIDA, Compra.Estado.CANCELADA)) {
            compra.setEstado(e);
            assertError(403, () -> service.autorizar("ana", 7L, null));
            assertError(403, () -> service.autorizar("ana", 7L, 20L));
        }
        assertError(404, () -> service.autorizar("luis", 7L, 20L));
        verify(archivos, never()).findAllByVariante_VarianteIdIn(any());
    }

    // RF-25 CA-1
    @Test void registraCadaArchivoConUsuarioFechaEIp() {
        List<Descarga> guardadas = new ArrayList<>();
        when(descargas.saveAll(any())).thenAnswer(x -> { guardadas.addAll(x.getArgument(0)); return guardadas; });
        com.miproyecto.backend.usuario.model.Usuario ana = new com.miproyecto.backend.usuario.model.Usuario();
        compra.setUsuario(ana);
        when(archivos.getReferenceById(any())).thenAnswer(x -> todos.stream().filter(f -> f.getFileId().equals(x.getArgument(0))).findFirst().orElseThrow());
        service.registrar(7L, service.autorizar("ana", 7L, null).archivos(), "2001:db8::7");
        assertEquals(List.of(20L, 21L, 10L), guardadas.stream().map(d -> d.getFontFile().getFileId()).toList());
        for (Descarga d : guardadas) {
            assertSame(ana, d.getUsuario());
            assertSame(familia, d.getDetalleCompra());
            assertEquals("2001:db8::7", d.getIp());
            assertNotNull(d.getFecha());
        }
    }

    private Variante peso(long id, String nombre, int grosor, Estilo estilo) {
        Peso p = new Peso();
        p.setNombre(nombre); p.setGrosor((short) grosor);
        Variante v = new Variante();
        v.setVarianteId(id); v.setPeso(p); v.setEstilo(estilo); v.setTipografia(slab);
        return v;
    }

    private void archivo(long id, Variante v, FontFile.Formato formato) {
        FontFile f = new FontFile();
        f.setFileId(id); f.setVariante(v); f.setFormato(formato); f.setStorageKey("k" + id);
        todos.add(f);
    }

    private static void assertError(int status, org.junit.jupiter.api.function.Executable accion) {
        assertEquals(status, assertThrows(ResponseStatusException.class, accion).getStatusCode().value());
    }
}
