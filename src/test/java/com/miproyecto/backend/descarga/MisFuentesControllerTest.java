package com.miproyecto.backend.descarga;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.miproyecto.backend.config.*;
import com.miproyecto.backend.descarga.controller.MisFuentesController;
import com.miproyecto.backend.descarga.service.BibliotecaService;
import com.miproyecto.backend.descarga.service.BibliotecaService.Permiso;
import com.miproyecto.backend.descarga.service.BibliotecaService.Permitido;
import com.miproyecto.backend.descarga.service.DescargaService;
import com.miproyecto.backend.storage.FontStorage;
import com.miproyecto.backend.storage.StorageException;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** RF-24 · Descarga completa con el almacenamiento simulado. */
@WebMvcTest(controllers = MisFuentesController.class)
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class, DescargaService.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class MisFuentesControllerTest {
    private static final String RUTA = "/api/mis-fuentes/7/descarga";
    @Autowired MockMvc mvc;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean com.miproyecto.backend.auth.repository.RefreshTokenRepository refreshTokenRepository;
    @MockitoBean BibliotecaService biblioteca;
    @MockitoBean FontStorage storage;
    @MockitoBean SupabaseProperties supabase;
    private final Permitido bold = new Permitido(20L, "fonts/x/bold.ttf", "x-Bold.ttf"), light = new Permitido(21L, "fonts/x/light.ttf", "x-Light.ttf");

    @BeforeEach void setup() {
        when(supabase.getBucketPrivate()).thenReturn("privado");
        when(storage.read("privado", "fonts/x/bold.ttf")).thenReturn(new byte[] {1, 2, 3});
        when(storage.read("privado", "fonts/x/light.ttf")).thenReturn(new byte[] {4});
    }

    private static RequestPostProcessor usuario(String nombre, String rol) {
        return jwt().jwt(j -> j.subject(nombre)).authorities(List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    @Test void soloParaClientes() throws Exception {
        for (String ruta : List.of("/api/mis-fuentes", RUTA)) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
            mvc.perform(get(ruta).with(usuario("admin", "ADMIN"))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(biblioteca, storage);
        mvc.perform(get("/api/mis-fuentes").with(usuario("ana", "CLIENTE"))).andExpect(status().isOk());
        verify(biblioteca).ver("ana");
    }

    // RN-7 y RN-9
    @Test void entregaUnArchivoOTodoEnZip() throws Exception {
        when(biblioteca.autorizar("ana1", 7L, 20L)).thenReturn(new Permiso("x", List.of(bold)));
        when(biblioteca.autorizar("ana1", 7L, null)).thenReturn(new Permiso("x", List.of(bold, light)));
        mvc.perform(get(RUTA).param("archivo", "20").header("X-Forwarded-For", "1.2.3.4").with(r -> { r.setRemoteAddr("203.0.113.9"); return r; }).with(usuario("ana1", "CLIENTE"))).andExpect(status().isOk())
                .andExpect(content().bytes(new byte[] {1, 2, 3})).andExpect(header().string("Content-Disposition", "attachment; filename=\"x-Bold.ttf\""))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        byte[] zip = mvc.perform(get(RUTA).with(usuario("ana1", "CLIENTE"))).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"x.zip\"")).andReturn().getResponse().getContentAsByteArray();
        List<String> dentro = new ArrayList<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var e = z.getNextEntry(); e != null; e = z.getNextEntry()) dentro.add(e.getName() + ":" + z.readAllBytes().length);
        }
        assertEquals(List.of("x-Bold.ttf:3", "x-Light.ttf:1"), dentro);
        verify(biblioteca).registrar(7L, List.of(bold), "203.0.113.9");                                  // no la cabecera inventada
        verify(biblioteca).registrar(7L, List.of(bold, light), "127.0.0.1");
    }

    // CA-1
    @Test void sinPermisoNoSeLeeElAlmacenamiento() throws Exception {
        when(biblioteca.autorizar(any(), any(), any())).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes descargar fuentes de una compra pagada"));
        mvc.perform(get(RUTA).with(usuario("ana2", "CLIENTE"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("Solo puedes descargar fuentes de una compra pagada"));
        verifyNoInteractions(storage);
        verify(biblioteca, never()).registrar(any(), any(), any());
    }

    @Test void siElAlmacenamientoFallaNoEntregaUnZipIncompletoNiDaDetalles() throws Exception {
        when(biblioteca.autorizar("ana3", 7L, null)).thenReturn(new Permiso("x", List.of(bold, light)));
        when(storage.read("privado", "fonts/x/light.ttf")).thenThrow(new StorageException(404, "bucket privado"));
        mvc.perform(get(RUTA).with(usuario("ana3", "CLIENTE"))).andExpect(status().isBadGateway())
                .andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(jsonPath("$.mensaje").value("No pudimos preparar tu descarga. Inténtalo de nuevo."));
        verify(biblioteca, never()).registrar(any(), any(), any());
    }

    // RF-25 RN-12
    @Test void sinAuditoriaNoHayDescarga() throws Exception {
        when(biblioteca.autorizar("ana6", 7L, 20L)).thenReturn(new Permiso("x", List.of(bold)));
        doThrow(new IllegalStateException("bd")).when(biblioteca).registrar(any(), any(), any());
        mvc.perform(get(RUTA).param("archivo", "20").with(usuario("ana6", "CLIENTE"))).andExpect(status().isBadGateway())
                .andExpect(header().doesNotExist("Content-Disposition"));
    }

    // RN-10
    @Test void limitaLasDescargasSeguidasPorCliente() throws Exception {
        when(biblioteca.autorizar(any(), any(), any())).thenReturn(new Permiso("x", List.of(bold)));
        for (int i = 0; i < 30; i++) mvc.perform(get(RUTA).param("archivo", "20").with(usuario("ana4", "CLIENTE"))).andExpect(status().isOk());
        mvc.perform(get(RUTA).param("archivo", "20").with(usuario("ANA4", "CLIENTE"))).andExpect(status().isTooManyRequests());
        mvc.perform(get(RUTA).param("archivo", "20").with(usuario("ana5", "CLIENTE"))).andExpect(status().isOk());
    }
}
