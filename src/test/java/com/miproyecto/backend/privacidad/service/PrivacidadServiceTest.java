package com.miproyecto.backend.privacidad.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import com.miproyecto.backend.privacidad.dto.PrivacidadDtos.AceptarPoliticaRequest;
import com.miproyecto.backend.privacidad.dto.PrivacidadDtos.Origen;
import com.miproyecto.backend.privacidad.model.Consentimiento;
import com.miproyecto.backend.privacidad.repository.ConsentimientoRepository;
import com.miproyecto.backend.usuario.dto.UsuarioCreateRequest;
import com.miproyecto.backend.usuario.dto.UsuarioResponse;
import com.miproyecto.backend.usuario.foto.AvatarStorage;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import com.miproyecto.backend.usuario.service.UsuarioService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** RNF-01 · Autorización del tratamiento de datos y derechos del titular. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PrivacidadServiceTest {
    @Mock ConsentimientoRepository consentimientos;
    @Mock UsuarioRepository usuarios;
    @Mock UsuarioService usuarioService;
    @Mock PasswordEncoder encoder;
    @Mock AvatarStorage avatares;
    @Mock RefreshTokenRepository refreshRepository;
    PrivacidadService service;
    Usuario ana;
    final List<Consentimiento> guardados = new ArrayList<>();
    static final Origen ORIGEN = new Origen("10.0.0.1", "Firefox");

    @BeforeEach void setup() {
        service = new PrivacidadService(consentimientos, usuarios, usuarioService,
                new PoliticaTratamiento("1.0", LocalDate.of(2026, 12, 20)), encoder, avatares, refreshRepository);
        ana = new Usuario(); ReflectionTestUtils.setField(ana, "usuarioId", 7L);
        ana.setUsername("ana"); ana.setNombre("Ana"); ana.setApellidos("Pérez"); ana.setEmail("ana@example.com");
        ana.setTelefono("3001234567"); ana.setPasswordHash("hash"); ana.setFotoKey("foto.png");
        when(usuarios.findWithCiudadByUsernameIgnoreCase("ana")).thenReturn(Optional.of(ana));
        when(usuarios.getReferenceById(7L)).thenReturn(ana);
        // El repositorio simulado guarda en memoria y devuelve la fila más reciente por tipo.
        when(consentimientos.save(any())).thenAnswer(i -> { guardados.add(i.getArgument(0)); return i.getArgument(0); });
        when(consentimientos.findFirstByUsuarioUsuarioIdAndTipoOrderByFechaDescConsentimientoIdDesc(anyLong(), any()))
                .thenAnswer(i -> guardados.stream().filter(c -> c.getTipo() == i.getArgument(1))
                        .reduce((a, b) -> b));
        when(consentimientos.findByUsuarioUsuarioIdOrderByFechaDescConsentimientoIdDesc(anyLong()))
                .thenAnswer(i -> guardados.reversed());
    }

    private UsuarioCreateRequest registro(Boolean tratamiento, Boolean marketing) {
        return new UsuarioCreateRequest("Ana", "Pérez", "ana", "ana@example.com", "clave1234", null, null, null, null, null,
                tratamiento, marketing);
    }

    // RN-1
    @Test void registroSinAceptarEsRechazado() {
        for (Boolean valor : new Boolean[] {null, false}) {
            var ex = assertThrows(ResponseStatusException.class, () -> service.registrar(registro(valor, true), false, ORIGEN));
            assertEquals(400, ex.getStatusCode().value());
            assertEquals(PrivacidadService.MENSAJE_ACEPTAR_REQUERIDO, ex.getReason());
        }
        verify(usuarioService, never()).crear(any(), anyBoolean());
    }

    // RN-2
    @Test void registroGuardaPruebaDeLaAutorizacion() {
        UsuarioResponse creado = mock(UsuarioResponse.class); when(creado.usuarioId()).thenReturn(7L);
        when(usuarioService.crear(any(), eq(false))).thenReturn(creado);
        service.registrar(registro(true, false), false, ORIGEN);
        assertEquals(1, guardados.size());                          // sin marketing no se guarda esa autorización
        Consentimiento t = guardados.get(0);
        assertEquals(Consentimiento.Tipo.TRATAMIENTO, t.getTipo());
        assertTrue(t.isAceptado());
        assertEquals("1.0", t.getVersionPolitica());
        assertEquals("10.0.0.1", t.getIp());
        assertEquals("Firefox", t.getUserAgent());
        assertNotNull(t.getFecha());
        assertFalse(service.estado("ana").marketing());
    }

    @Test void administradorCreaSinAutorizacionYElTitularLaDaAlEntrar() {
        UsuarioResponse creado = mock(UsuarioResponse.class); when(creado.usuarioId()).thenReturn(7L);
        when(usuarioService.crear(any(), eq(true))).thenReturn(creado);
        service.registrar(registro(null, null), true, ORIGEN);
        assertTrue(guardados.isEmpty());
        assertTrue(service.estado("ana").requiereAceptar());
    }

    // RN-4
    @Test void requiereAceptarSiNoHayVersionVigente() {
        assertTrue(service.estado("ana").requiereAceptar());
        guardados.add(new Consentimiento(ana, Consentimiento.Tipo.TRATAMIENTO, "0.9", true, null, null));
        var estado = service.estado("ana");
        assertTrue(estado.requiereAceptar());                       // aceptó una versión anterior
        assertEquals("0.9", estado.versionAceptada());
        service.aceptar("ana", new AceptarPoliticaRequest("1.0"), ORIGEN);
        estado = service.estado("ana");
        assertFalse(estado.requiereAceptar());
        assertEquals("1.0", estado.versionAceptada());
        assertNotNull(estado.aceptadaEn());
    }

    // RN-5
    @Test void aceptarOtraVersionEsRechazado() {
        var ex = assertThrows(ResponseStatusException.class, () -> service.aceptar("ana", new AceptarPoliticaRequest("0.9"), ORIGEN));
        assertEquals(409, ex.getStatusCode().value());
        assertTrue(guardados.isEmpty());
    }

    // RN-6
    @Test void marketingSeActivaYDesactiva() {
        assertFalse(service.estado("ana").marketing());
        assertTrue(service.marketing("ana", true, ORIGEN).marketing());
        assertTrue(service.marketing("ana", true, ORIGEN).marketing());       // sin cambio no agrega filas
        assertFalse(service.marketing("ana", false, ORIGEN).marketing());
        assertEquals(2, guardados.size());
    }

    // RN-7
    @Test void exportaPerfilYAutorizaciones() {
        guardados.add(new Consentimiento(ana, Consentimiento.Tipo.TRATAMIENTO, "1.0", true, "10.0.0.1", "Firefox"));
        var datos = service.exportar("ana");
        assertTrue(datos.containsKey("perfil"));
        assertEquals(1, ((List<?>) datos.get("autorizaciones")).size());
        verify(usuarioService).obtenerPorUsername("ana");
    }

    // RN-8
    @Test void eliminarConPasswordIncorrectaNoHaceNada() {
        when(encoder.matches("mala", "hash")).thenReturn(false);
        var ex = assertThrows(ResponseStatusException.class, () -> service.eliminarCuenta("ana", "mala", ORIGEN));
        assertEquals(400, ex.getStatusCode().value());
        verify(usuarios, never()).delete(any());
        verify(refreshRepository, never()).revokeAllByUsuarioId(any());
    }

    // RN-9
    @Test void eliminarSinComprasBorraLaCuentaYSuFoto() {
        when(encoder.matches("clave1234", "hash")).thenReturn(true);
        service.eliminarCuenta("ana", "clave1234", ORIGEN);
        verify(refreshRepository).revokeAllByUsuarioId(7L);
        verify(usuarios).delete(ana);
        verify(avatares).borrarSilencioso("foto.png");
    }

    @Test void eliminarConComprasAnonimiza() {
        when(encoder.matches("clave1234", "hash")).thenReturn(true);
        when(encoder.encode(any())).thenReturn("aleatoria");
        when(usuarios.tieneCompras(7L)).thenReturn(true);
        service.eliminarCuenta("ana", "clave1234", ORIGEN);
        verify(usuarios, never()).delete(any());
        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).save(guardado.capture());
        Usuario u = guardado.getValue();
        assertEquals(PrivacidadService.NOMBRE_ANONIMO, u.getNombre());
        assertNull(u.getApellidos()); assertNull(u.getTelefono()); assertNull(u.getCiudad()); assertNull(u.getFotoKey());
        assertTrue(u.getUsername().startsWith("eliminado-"));
        assertTrue(u.getEmail().endsWith("@eliminado.invalid"));
        assertEquals("aleatoria", u.getPasswordHash());
        assertEquals(Usuario.Estado.INACTIVO, u.getEstado());
        assertTrue(guardados.stream().noneMatch(Consentimiento::isAceptado));   // queda registrada la revocación
        verify(avatares).borrarSilencioso("foto.png");
    }
}
