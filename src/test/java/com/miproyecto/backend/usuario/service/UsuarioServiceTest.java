package com.miproyecto.backend.usuario.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import com.miproyecto.backend.ciudad.repository.CiudadRepository;
import com.miproyecto.backend.usuario.dto.CambioPasswordRequest;
import com.miproyecto.backend.usuario.dto.UsuarioCreateRequest;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {
    @Mock UsuarioRepository repository;
    @Mock CiudadRepository ciudadRepository;
    @Mock PasswordEncoder encoder;
    @Mock com.miproyecto.backend.ubicacion.service.UbicacionService ubicacionService;
    @Mock com.miproyecto.backend.notificacion.EmailService emailService;
    UsuarioService service;
    static final com.miproyecto.backend.ubicacion.dto.UbicacionDtos.UbicacionRequest UB =
            new com.miproyecto.backend.ubicacion.dto.UbicacionDtos.UbicacionRequest("CO", "SAN", 20768L);
    @BeforeEach void setup() { service = new UsuarioService(repository, ciudadRepository, encoder, ubicacionService, emailService, mock(com.miproyecto.backend.usuario.foto.AvatarStorage.class), mock(com.miproyecto.backend.auth.repository.RefreshTokenRepository.class)); }

    @Test void registroPublicoSinUbicacionEsRechazado() {
        var sinUbicacion = new UsuarioCreateRequest("Ana", "Pérez", "ana", "ana@example.com", "clave1234", null, null, null, null, null);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.crear(sinUbicacion));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals(UsuarioService.MENSAJE_UBICACION_REQUERIDA, ex.getReason());
        verify(repository, never()).save(any());
    }

    @Test void registroPublicoGuardaLaCiudadResuelta() {
        var ciudad = new com.miproyecto.backend.ciudad.model.Ciudad(); ciudad.setNombre("Bucaramanga");
        when(ubicacionService.resolver(UB)).thenReturn(ciudad);
        when(encoder.encode(any())).thenReturn("h");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var r = service.crear(new UsuarioCreateRequest("Ana", "Pérez", "ana", "ana@example.com", "clave1234", null, null, null, null, UB));
        assertEquals("Bucaramanga", r.ciudad().nombre());
    }

    @Test void administradorPuedeCrearSinUbicacion() {
        when(encoder.encode(any())).thenReturn("h");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        assertDoesNotThrow(() -> service.crear(new UsuarioCreateRequest("Ana", "Pérez", "ana", "ana@example.com", "clave1234", null, null, null, null, null), true));
    }

    @Test void creaUsuarioConPasswordHasheadaYRespuestaSinHash() {
        UsuarioCreateRequest request = new UsuarioCreateRequest("Ana", "Pérez", "ana", "ana@example.com",
                "clave1234", null, Usuario.TipoCliente.PERSONA, null, null, UB);
        when(repository.existsByUsernameIgnoreCase("ana")).thenReturn(false);
        when(repository.existsByEmailIgnoreCase("ana@example.com")).thenReturn(false);
        when(encoder.encode("clave1234")).thenReturn("bcrypt-hash");
        when(repository.save(any())).thenAnswer(invocation -> { Usuario u = invocation.getArgument(0); u.setUsuarioId(9L); return u; });
        var response = service.crear(request);
        assertEquals(Usuario.Rol.CLIENTE, response.rol());
        assertEquals("ana", response.username());
        verify(encoder).encode("clave1234");
        assertFalse(response.toString().contains("bcrypt-hash"));
    }

    @Test void creaClienteSinTipoClienteUsaPersonaCuandoTieneApellidos() {
        UsuarioCreateRequest request = new UsuarioCreateRequest("Ana", "Pérez", "ana", "ana@example.com",
                "clave1234", null, null, null, null, UB);
        when(repository.existsByUsernameIgnoreCase("ana")).thenReturn(false);
        when(repository.existsByEmailIgnoreCase("ana@example.com")).thenReturn(false);
        when(encoder.encode("clave1234")).thenReturn("bcrypt-hash");
        when(repository.save(any())).thenAnswer(invocation -> { Usuario u = invocation.getArgument(0); u.setUsuarioId(10L); return u; });
        var response = service.crear(request);
        assertEquals(Usuario.Rol.CLIENTE, response.rol());
        assertEquals(Usuario.TipoCliente.PERSONA, response.tipoCliente());
        assertEquals("Pérez", response.apellidos());
    }

    @Test void usernameDuplicadoResponde409() {
        when(repository.existsByUsernameIgnoreCase("ana")).thenReturn(true);
        var request = new UsuarioCreateRequest("Ana", null, "ana", "a@example.com", "clave1234", null,
                Usuario.TipoCliente.EMPRESA, null, null, UB);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.crear(request));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test void cambiaPasswordSoloConPasswordActualValida() {
        Usuario user = new Usuario(); user.setPasswordHash("old-hash");
        when(repository.findWithCiudadByUsuarioId(4L)).thenReturn(Optional.of(user));
        when(encoder.matches("actual123", "old-hash")).thenReturn(true);
        when(encoder.encode("nueva1234")).thenReturn("new-hash");
        service.cambiarPassword(4L, new CambioPasswordRequest("actual123", "nueva1234"));
        assertEquals("new-hash", user.getPasswordHash());
    }
}
