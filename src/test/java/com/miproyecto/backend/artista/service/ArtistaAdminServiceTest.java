package com.miproyecto.backend.artista.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.artista.dto.ArtistaAdminRequest;
import com.miproyecto.backend.artista.foto.FotoArtistaStorage;
import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.artista.repository.ArtistaRepository;
import com.miproyecto.backend.config.SupabaseProperties;
import com.miproyecto.backend.storage.FontStorage;
import com.miproyecto.backend.storage.StorageException;
import com.miproyecto.backend.usuario.foto.ImagenPerfil;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/** RF-10 · Gestión de artistas (docs/specs/RF-10-perfil-artista.md). */
@ExtendWith(MockitoExtension.class)
class ArtistaAdminServiceTest {
    static final String CDN = "https://cdn/fotos-artistas/";
    @Mock ArtistaRepository repository;
    @Mock FontStorage storage;
    ArtistaAdminService service;
    Artista roda;

    @BeforeEach void setup() {
        service = new ArtistaAdminService(repository, new FotoArtistaStorage(storage, new SupabaseProperties()));
        roda = new Artista("Roda Bole"); roda.setArtistaId(7L); roda.setPais("Colombia"); roda.setBiografia("Diseña letras.");
        lenient().when(repository.findById(7L)).thenReturn(Optional.of(roda));
        lenient().when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        lenient().when(storage.publicUrl(anyString(), anyString())).thenAnswer(i -> "https://cdn/" + i.getArgument(0) + "/" + i.getArgument(1));
    }

    static ArtistaAdminRequest datos(Boolean quitarFoto) { return new ArtistaAdminRequest(" Roda Bole ", " Colombia ", "  ", quitarFoto); }

    static byte[] jpeg() throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB), "jpeg", out);
        return out.toByteArray();
    }

    // RN-6, RN-7
    @Test void creaConFotoReducidaYDatosLimpios() throws Exception {
        var r = service.crear(datos(null), jpeg());
        var key = ArgumentCaptor.forClass(String.class);
        var bytes = ArgumentCaptor.forClass(byte[].class);
        verify(storage).save(eq("fotos-artistas"), key.capture(), bytes.capture(), eq("image/jpeg"));
        assertTrue(key.getValue().matches("artistas/[0-9a-f-]{36}\\.jpg"), key.getValue());
        assertEquals(512, ImageIO.read(new ByteArrayInputStream(bytes.getValue())).getWidth());
        assertEquals(CDN + key.getValue(), r.fotoUrl());
        assertEquals("Roda Bole", r.nombre());
        assertEquals("Colombia", r.pais());
        assertNull(r.biografia());
        assertEquals(Artista.Estado.ACTIVO, r.estado());
    }

    @Test void creaSinFoto() {
        assertNull(service.crear(datos(null), null).fotoUrl());
        verify(storage, never()).save(any(), any(), any(), any());
    }

    @Test void rechazaUnArchivoQueNoEsImagenSinGuardarNada() {
        var ex = assertThrows(ResponseStatusException.class, () -> service.actualizar(7L, datos(null), "<script>".getBytes()));
        assertEquals(ImagenPerfil.MENSAJE_FORMATO, ex.getReason());
        verifyNoInteractions(storage);
        verify(repository, never()).save(any());
    }

    // RN-8
    @Test void siSupabaseFallaDevuelve503YNoCambiaAlArtista() throws Exception {
        roda.setFotoUrl(CDN + "artistas/vieja.jpg");
        doThrow(new StorageException(500, "boom")).when(storage).save(any(), any(), any(), any());
        var ex = assertThrows(ResponseStatusException.class,
                () -> service.actualizar(7L, new ArtistaAdminRequest("Otro", "Perú", null, null), jpeg()));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
        assertEquals("Roda Bole", roda.getNombre());
        assertEquals(CDN + "artistas/vieja.jpg", roda.getFotoUrl());
        verify(repository, never()).save(any());
        verify(storage, never()).delete(any(), any());
    }

    @Test void laFotoAnteriorSoloSeBorraAlConfirmar() throws Exception {
        roda.setFotoUrl(CDN + "artistas/vieja.jpg");
        enTransaccion(() -> service.actualizar(7L, datos(null), jpeg()), TransactionSynchronization.STATUS_COMMITTED);
        verify(storage).delete("fotos-artistas", "artistas/vieja.jpg");
        verify(storage, times(1)).delete(any(), any());
    }

    @Test void siLaTransaccionFallaSeBorraLaNueva() throws Exception {
        roda.setFotoUrl(CDN + "artistas/vieja.jpg");
        enTransaccion(() -> service.actualizar(7L, datos(null), jpeg()), TransactionSynchronization.STATUS_ROLLED_BACK);
        verify(storage, never()).delete("fotos-artistas", "artistas/vieja.jpg");
        verify(storage, times(1)).delete(eq("fotos-artistas"), startsWith("artistas/"));
    }

    // RN-9
    @Test void quitarLaFotoNoTocaUnaUrlExterna() {
        roda.setFotoUrl("https://otro-sitio.com/foto.jpg");
        assertNull(service.actualizar(7L, datos(true), null).fotoUrl());
        verify(storage, never()).delete(any(), any());
    }

    @Test void editarSinTocarLaFotoLaConserva() {
        roda.setFotoUrl(CDN + "artistas/vieja.jpg");
        assertEquals(CDN + "artistas/vieja.jpg", service.actualizar(7L, datos(false), null).fotoUrl());
        verify(storage, never()).delete(any(), any());
    }

    // RN-5
    @Test void listaNormalizandoLaBusqueda() {
        var fila = new ArtistaRepository.AdminListado() {
            public Long getId() { return 7L; }
            public String getNombre() { return "José_"; }
            public String getPais() { return "Colombia"; }
            public String getFotoUrl() { return null; }
            public Artista.Estado getEstado() { return Artista.Estado.INACTIVO; }
            public Long getTotalFuentes() { return 4L; }
        };
        when(repository.buscarAdmin("jose\\_", PageRequest.of(1, 5))).thenReturn(new PageImpl<>(List.of(fila), PageRequest.of(1, 5), 6));
        var r = service.listar(" JOSÉ_ ", 1, 5);
        assertEquals(4, r.items().getFirst().totalFuentes());
        assertEquals(2, r.totalPages());
        assertThrows(ResponseStatusException.class, () -> service.listar(null, -1, 5));
        assertThrows(ResponseStatusException.class, () -> service.listar(null, 0, 0));
    }

    // RN-10
    @Test void cambiaElEstado() {
        assertEquals(Artista.Estado.INACTIVO, service.cambiarEstado(7L, Artista.Estado.INACTIVO).estado());
        when(repository.findById(99L)).thenReturn(Optional.empty());
        var ex = assertThrows(ResponseStatusException.class, () -> service.cambiarEstado(99L, Artista.Estado.ACTIVO));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    interface Accion { void run() throws Exception; }

    private static void enTransaccion(Accion accion, int resultado) throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            accion.run();
            TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(resultado));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
