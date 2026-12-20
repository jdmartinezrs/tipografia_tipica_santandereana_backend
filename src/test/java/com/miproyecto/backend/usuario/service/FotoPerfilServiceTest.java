package com.miproyecto.backend.usuario.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.ciudad.repository.CiudadRepository;
import com.miproyecto.backend.notificacion.EmailService;
import com.miproyecto.backend.storage.StorageException;
import com.miproyecto.backend.ubicacion.service.UbicacionService;
import com.miproyecto.backend.usuario.foto.AvatarStorage;
import com.miproyecto.backend.usuario.foto.ImagenPerfil;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

/** RF-05 · Foto de perfil (docs/specs/RF-05-foto-perfil.md). */
@ExtendWith(MockitoExtension.class)
class FotoPerfilServiceTest {
    @Mock UsuarioRepository repository;
    @Mock AvatarStorage avatares;
    FotoPerfilService service;
    Usuario ana;

    @BeforeEach void setup() {
        UsuarioService usuarios = new UsuarioService(repository, mock(CiudadRepository.class), mock(PasswordEncoder.class),
                mock(UbicacionService.class), mock(EmailService.class), avatares, mock(com.miproyecto.backend.auth.repository.RefreshTokenRepository.class));
        service = new FotoPerfilService(repository, usuarios, avatares);
        ana = new Usuario(); ana.setUsuarioId(5L); ana.setUsername("ana"); ana.setNombre("Ana"); ana.setEmail("ana@correo.com");
        ana.setRol(Usuario.Rol.CLIENTE);
        lenient().when(repository.findWithCiudadByUsernameIgnoreCase("ana")).thenReturn(Optional.of(ana));
        lenient().when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        lenient().when(avatares.url(anyString())).thenAnswer(i -> "https://cdn/" + i.getArgument(0));
    }

    static byte[] imagen(int w, int h, boolean alfa, String formato) throws Exception {
        BufferedImage img = new BufferedImage(w, h, alfa ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics(); g.setColor(new Color(200, 150, 50, alfa ? 120 : 255)); g.fillRect(0, 0, w, h); g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream(); ImageIO.write(img, formato, out); return out.toByteArray();
    }

    // CA-1
    @Test void subeJpegRedimensionado() throws Exception {
        var r = service.subir("ana", imagen(800, 600, false, "jpeg"));
        ArgumentCaptor<byte[]> bytes = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(avatares).guardar(key.capture(), bytes.capture(), eq("image/jpeg"));
        assertTrue(key.getValue().matches("usuarios/5/[0-9a-f-]{36}\\.jpg"), key.getValue());
        BufferedImage guardada = ImageIO.read(new ByteArrayInputStream(bytes.getValue()));
        assertEquals(ImagenPerfil.LADO, guardada.getWidth());
        assertEquals(ImagenPerfil.LADO, guardada.getHeight());
        assertEquals(key.getValue(), ana.getFotoKey());
        assertEquals("https://cdn/" + key.getValue(), r.fotoUrl());
    }

    // CA-2
    @Test void pngConTransparenciaSigueSiendoPng() throws Exception {
        service.subir("ana", imagen(300, 300, true, "png"));
        verify(avatares).guardar(endsWith(".png"), any(), eq("image/png"));
    }

    @Test void pngSinTransparenciaSeGuardaComoJpeg() throws Exception {
        service.subir("ana", imagen(300, 300, false, "png"));
        verify(avatares).guardar(endsWith(".jpg"), any(), eq("image/jpeg"));
    }

    // CA-3
    @Test void rechazaArchivoQueNoEsImagen() {
        var ex = assertThrows(ResponseStatusException.class, () -> service.subir("ana", "<script>alert(1)</script>".getBytes()));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals(ImagenPerfil.MENSAJE_FORMATO, ex.getReason());
        verifyNoInteractions(avatares);
    }

    @Test void rechazaJpegCorrupto() {
        byte[] falso = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3, 4};
        var ex = assertThrows(ResponseStatusException.class, () -> service.subir("ana", falso));
        assertEquals(ImagenPerfil.MENSAJE_FORMATO, ex.getReason());
    }

    // CA-4
    @Test void rechazaArchivoGrande() {
        var ex = assertThrows(ResponseStatusException.class, () -> service.subir("ana", new byte[ImagenPerfil.MAX_BYTES + 1]));
        assertEquals(ImagenPerfil.MENSAJE_GRANDE, ex.getReason());
    }

    @Test void rechazaArchivoVacio() {
        var ex = assertThrows(ResponseStatusException.class, () -> service.subir("ana", new byte[0]));
        assertEquals(ImagenPerfil.MENSAJE_VACIA, ex.getReason());
    }

    @Test void rechazaDimensionesExcesivas() throws Exception {
        var ex = assertThrows(ResponseStatusException.class, () -> service.subir("ana", imagen(6001, 10, false, "png")));
        assertEquals(ImagenPerfil.MENSAJE_DIMENSIONES, ex.getReason());
        verifyNoInteractions(avatares);
    }

    // CA-5 (sin transacción activa, la limpieza corre de inmediato)
    @Test void cambiarFotoBorraLaAnterior() throws Exception {
        ana.setFotoKey("usuarios/5/vieja.jpg");
        service.subir("ana", imagen(100, 100, false, "jpeg"));
        verify(avatares).borrarSilencioso("usuarios/5/vieja.jpg");
        assertNotEquals("usuarios/5/vieja.jpg", ana.getFotoKey());
    }

    // CA-6
    @Test void quitarFoto() {
        ana.setFotoKey("usuarios/5/vieja.jpg");
        var r = service.quitar("ana");
        assertNull(r.fotoUrl());
        assertNull(ana.getFotoKey());
        verify(avatares).borrarSilencioso("usuarios/5/vieja.jpg");
    }

    @Test void quitarSinFotoNoHaceNada() {
        assertNull(service.quitar("ana").fotoUrl());
        verify(repository, never()).save(any());
        verify(avatares, never()).borrarSilencioso(any());
    }

    // CA-7
    @Test void falloDeStorageDevuelve503() throws Exception {
        ana.setFotoKey("usuarios/5/vieja.jpg");
        doThrow(new StorageException(500, "boom")).when(avatares).guardar(anyString(), any(), anyString());
        var ex = assertThrows(ResponseStatusException.class, () -> service.subir("ana", imagen(100, 100, false, "jpeg")));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
        assertEquals("usuarios/5/vieja.jpg", ana.getFotoKey());
        verify(repository, never()).save(any());
    }
}
