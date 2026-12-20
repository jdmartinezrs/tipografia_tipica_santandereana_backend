package com.miproyecto.backend.usuario.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.miproyecto.backend.ciudad.model.Ciudad;
import com.miproyecto.backend.ciudad.repository.CiudadRepository;
import com.miproyecto.backend.departamento.model.Departamento;
import com.miproyecto.backend.notificacion.EmailService;
import com.miproyecto.backend.pais.model.Pais;
import com.miproyecto.backend.ubicacion.dto.UbicacionDtos.UbicacionRequest;
import com.miproyecto.backend.ubicacion.service.UbicacionService;
import com.miproyecto.backend.usuario.dto.UsuarioMeUpdateRequest;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

/** RF-04 · Edición de perfil de cliente (docs/specs/RF-04-edicion-perfil-cliente.md). */
@ExtendWith(MockitoExtension.class)
class UsuarioPerfilServiceTest {
    @Mock UsuarioRepository repository;
    @Mock CiudadRepository ciudadRepository;
    @Mock PasswordEncoder encoder;
    @Mock UbicacionService ubicacionService;
    @Mock EmailService emailService;
    UsuarioService service;
    Usuario ana;

    @BeforeEach void setup() {
        service = new UsuarioService(repository, ciudadRepository, encoder, ubicacionService, emailService, mock(com.miproyecto.backend.usuario.foto.AvatarStorage.class), mock(com.miproyecto.backend.auth.repository.RefreshTokenRepository.class));
        ana = new Usuario(); ana.setUsuarioId(5L); ana.setUsername("ana"); ana.setNombre("Ana"); ana.setApellidos("Pérez");
        ana.setEmail("ana@correo.com"); ana.setPasswordHash("hash"); ana.setRol(Usuario.Rol.CLIENTE);
        ana.setTipoCliente(Usuario.TipoCliente.PERSONA);
        lenient().when(repository.findWithCiudadByUsernameIgnoreCase("ana")).thenReturn(Optional.of(ana));
        lenient().when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private static Ciudad bucaramanga() {
        Pais p = new Pais(); p.setCodigoIso("CO"); p.setNombre("Colombia"); p.setIndicativo("+57");
        Departamento d = new Departamento(); d.setPais(p); d.setCodigo("SAN"); d.setNombre("Santander");
        Ciudad c = new Ciudad(); c.setDepartamento(d); c.setCodigoExterno(20768L); c.setNombre("Bucaramanga");
        return c;
    }

    private UsuarioMeUpdateRequest req(String email, Usuario.TipoCliente tipo, UbicacionRequest ub, String password) {
        return new UsuarioMeUpdateRequest("Ana María", "Pérez", email, tipo, "3001234567", ub, password);
    }

    // CA-1
    @Test void obtenerPerfilIncluyeUbicacion() {
        ana.setCiudad(bucaramanga());
        var r = service.obtenerPorUsername("ana");
        assertEquals("ana@correo.com", r.email());
        assertEquals("CO", r.ubicacion().pais().iso2());
        assertEquals("SAN", r.ubicacion().departamento().iso());
        assertEquals(20768L, r.ubicacion().ciudad().id());
    }

    @Test void ciudadAntiguaSinCodigosNoRompeElPerfil() {
        Ciudad vieja = bucaramanga(); vieja.setCodigoExterno(null); ana.setCiudad(vieja);
        assertNull(service.obtenerPorUsername("ana").ubicacion());
    }

    // CA-2
    @Test void actualizarMeCambiaCamposSinTocarCorreo() {
        UbicacionRequest ub = new UbicacionRequest("CO", "SAN", 20768L);
        when(ubicacionService.resolver(ub)).thenReturn(bucaramanga());
        var r = service.actualizarMe("ana", req("ANA@correo.com", Usuario.TipoCliente.EMPRESA, ub, null));
        assertEquals("Ana María", r.nombre());
        assertEquals(Usuario.TipoCliente.EMPRESA, r.tipoCliente());
        assertEquals("Bucaramanga", r.ubicacion().ciudad().nombre());
        verify(encoder, never()).matches(any(), any());         // mismo correo (sin importar mayúsculas): no pide contraseña
        verifyNoInteractions(emailService);
    }

    @Test void ubicacionNulaConservaLaCiudad() {
        Ciudad actual = bucaramanga(); ana.setCiudad(actual);
        service.actualizarMe("ana", req("ana@correo.com", Usuario.TipoCliente.PERSONA, null, null));
        assertSame(actual, ana.getCiudad());
        verifyNoInteractions(ubicacionService);
    }

    @Test void cambiarCorreoConPasswordCorrectaAvisaAlCorreoAnterior() {
        when(encoder.matches("Clave123", "hash")).thenReturn(true);
        when(repository.existsByEmailIgnoreCaseAndUsuarioIdNot("nuevo@correo.com", 5L)).thenReturn(false);
        var r = service.actualizarMe("ana", req(" nuevo@correo.com ", Usuario.TipoCliente.PERSONA, null, "Clave123"));
        assertEquals("nuevo@correo.com", r.email());
        verify(emailService).enviarAvisoCambioCorreo("ana@correo.com", "Ana María", "n***@correo.com");
    }

    // CA-3
    @Test void correoDeOtroUsuarioDevuelve409() {
        when(encoder.matches("Clave123", "hash")).thenReturn(true);
        when(repository.existsByEmailIgnoreCaseAndUsuarioIdNot("pedro@correo.com", 5L)).thenReturn(true);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.actualizarMe("ana", req("pedro@correo.com", Usuario.TipoCliente.PERSONA, null, "Clave123")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals(UsuarioService.MENSAJE_CORREO_EN_USO, ex.getReason());
        assertEquals("ana@correo.com", ana.getEmail());
        verify(repository, never()).save(any());
    }

    @Test void cambiarCorreoSinPasswordEsRechazado() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.actualizarMe("ana", req("nuevo@correo.com", Usuario.TipoCliente.PERSONA, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals(UsuarioService.MENSAJE_PASSWORD_REQUERIDA, ex.getReason());
        verify(repository, never()).save(any());
    }

    @Test void cambiarCorreoConPasswordIncorrectaEsRechazado() {
        when(encoder.matches("mala", "hash")).thenReturn(false);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.actualizarMe("ana", req("nuevo@correo.com", Usuario.TipoCliente.PERSONA, null, "mala")));
        assertEquals(UsuarioService.MENSAJE_PASSWORD_INVALIDA, ex.getReason());
        verify(repository, never()).save(any());
    }

    // Edición parcial: null = sin cambios
    @Test void soloCambiarElNombreNoExigeLosDemasCampos() {
        ana.setTelefono("3001112233"); Ciudad actual = bucaramanga(); ana.setCiudad(actual);
        var soloNombre = new UsuarioMeUpdateRequest("Anita", null, null, null, null, null, null);
        var r = service.actualizarMe("ana", soloNombre);
        assertEquals("Anita", r.nombre());
        assertEquals("ana@correo.com", r.email());
        assertEquals("Pérez", r.apellidos());
        assertEquals(Usuario.TipoCliente.PERSONA, r.tipoCliente());
        assertEquals("3001112233", r.telefono());
        assertSame(actual, ana.getCiudad());
        verifyNoInteractions(ubicacionService, emailService);
    }

    @Test void soloCambiarLaCiudad() {
        UbicacionRequest ub = new UbicacionRequest("CO", "SAN", 20768L);
        when(ubicacionService.resolver(ub)).thenReturn(bucaramanga());
        var r = service.actualizarMe("ana", new UsuarioMeUpdateRequest(null, null, null, null, null, ub, null));
        assertEquals("Bucaramanga", r.ubicacion().ciudad().nombre());
        assertEquals("Ana", r.nombre());
    }

    @Test void datosAntiguosSinApellidosNoBloqueanOtrosCambios() {
        ana.setApellidos(null);                       // PERSONA sin apellidos (dato heredado)
        var r = service.actualizarMe("ana", new UsuarioMeUpdateRequest(null, null, null, null, "3009998877", null, null));
        assertEquals("3009998877", r.telefono());
    }

    @Test void textoVacioBorraTelefono() {
        ana.setTelefono("3001112233");
        assertNull(service.actualizarMe("ana", new UsuarioMeUpdateRequest(null, null, null, null, " ", null, null)).telefono());
    }

    @Test void nombreVacioEsRechazado() {
        assertThrows(ResponseStatusException.class,
                () -> service.actualizarMe("ana", new UsuarioMeUpdateRequest("  ", null, null, null, null, null, null)));
    }

    @Test void personaSinApellidosEsRechazada() {
        var sinApellidos = new UsuarioMeUpdateRequest("Ana", " ", "ana@correo.com", Usuario.TipoCliente.PERSONA, null, null, null);
        assertThrows(ResponseStatusException.class, () -> service.actualizarMe("ana", sinApellidos));
    }

    @Test void noCambiaCamposDeSeguridad() {
        service.actualizarMe("ana", req("ana@correo.com", Usuario.TipoCliente.PERSONA, null, null));
        assertEquals(Usuario.Rol.CLIENTE, ana.getRol());
        assertEquals("ana", ana.getUsername());
        assertEquals("hash", ana.getPasswordHash());
    }

    @Test void enmascaraCorreo() {
        assertEquals("j***@gmail.com", UsuarioService.enmascarar("juan@Gmail.com"));
        assertEquals("***@x.co", UsuarioService.enmascarar("a@x.co"));
    }
}
