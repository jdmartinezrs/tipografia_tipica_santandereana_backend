package com.miproyecto.backend.usuario.service;

import com.miproyecto.backend.ciudad.model.Ciudad;
import com.miproyecto.backend.ciudad.repository.CiudadRepository;
import com.miproyecto.backend.notificacion.EmailService;
import com.miproyecto.backend.ubicacion.service.UbicacionService;
import com.miproyecto.backend.usuario.dto.*;
import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import com.miproyecto.backend.usuario.foto.AvatarStorage;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.time.OffsetDateTime;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class UsuarioService {
    private final UsuarioRepository repository;
    private final CiudadRepository ciudadRepository;
    private final PasswordEncoder passwordEncoder;
    private final UbicacionService ubicacionService;
    private final EmailService emailService;
    private final AvatarStorage avatares;
    private final RefreshTokenRepository refreshRepository;
    public static final String MENSAJE_CORREO_EN_USO = "El correo ya está registrado por otro usuario.";
    public static final String MENSAJE_PASSWORD_REQUERIDA = "Para cambiar el correo ingresa tu contraseña actual.";
    public static final String MENSAJE_UBICACION_REQUERIDA = "Selecciona tu país, departamento y ciudad.";
    public static final String MENSAJE_PASSWORD_INVALIDA = "La contraseña actual no es válida.";
    public UsuarioService(UsuarioRepository repository, CiudadRepository ciudadRepository, PasswordEncoder passwordEncoder,
            UbicacionService ubicacionService, EmailService emailService, AvatarStorage avatares, RefreshTokenRepository refreshRepository) {
        this.repository = repository; this.ciudadRepository = ciudadRepository; this.passwordEncoder = passwordEncoder;
        this.ubicacionService = ubicacionService; this.emailService = emailService; this.avatares = avatares;
        this.refreshRepository = refreshRepository;
    }
    public Page<UsuarioResponse> listar(Pageable pageable) { return repository.findAllBy(pageable).map(this::aRespuesta); }
    public UsuarioResponse obtener(Long id) { return aRespuesta(buscar(id)); }
    public UsuarioResponse obtenerPorUsername(String username) {
        return repository.findWithCiudadByUsernameIgnoreCase(username).map(this::aRespuesta).orElseThrow(this::notFound);
    }
    @Transactional public UsuarioResponse crear(UsuarioCreateRequest r) {
        return crear(r, false);
    }
    @Transactional public UsuarioResponse crear(UsuarioCreateRequest r, boolean admin) {
        String username = r.username().trim();
        String email = r.email().trim();
        Usuario.Rol rol = admin && r.rol() != null ? r.rol() : Usuario.Rol.CLIENTE;
        // Los registros públicos son personas cliente salvo que un administrador
        // indique explícitamente otro tipo. Esto satisface el esquema legado, que
        // puede tener una restricción que exige tipo_cliente para CLIENTE.
        Usuario.TipoCliente tipoCliente = rol == Usuario.Rol.CLIENTE && r.tipoCliente() == null
                ? Usuario.TipoCliente.PERSONA : r.tipoCliente();
        validarUnicos(username, email, null);
        validarTipoCliente(rol, tipoCliente, r.apellidos());
        if (!admin && r.ubicacion() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MENSAJE_UBICACION_REQUERIDA);
        Usuario u = new Usuario(); u.setNombre(r.nombre()); u.setApellidos(r.apellidos()); u.setUsername(r.username().trim());
        u.setEmail(email); u.setPasswordHash(passwordEncoder.encode(r.password()));
        u.setRol(rol); u.setTipoCliente(tipoCliente);
        u.setCiudad(r.ubicacion() != null ? ubicacionService.resolver(r.ubicacion()) : ciudad(r.ciudadId()));
        u.setTelefono(r.telefono()); return aRespuesta(repository.save(u));
    }
    @Transactional public UsuarioResponse actualizar(Long id, UsuarioUpdateRequest r) {
        Usuario u = buscar(id); validarUnicos(r.username(), r.email(), id);
        validarTipoCliente(r.rol() == null ? u.getRol() : r.rol(), r.tipoCliente(), r.apellidos());
        u.setNombre(r.nombre()); u.setApellidos(r.apellidos()); u.setUsername(r.username().trim()); u.setEmail(r.email().trim());
        if (r.rol() != null) u.setRol(r.rol()); u.setTipoCliente(r.tipoCliente()); u.setCiudad(ciudad(r.ciudadId()));
        u.setTelefono(r.telefono()); if (r.estado() != null) u.setEstado(r.estado()); return aRespuesta(repository.save(u));
    }
    /**
     * RF-04 · Edición parcial del propio perfil: cada campo null se deja como está, así el cliente cambia solo lo que quiere.
     * En apellidos y teléfono, el texto vacío borra el valor. Rol, estado, bloqueo y username no cambian aquí.
     */
    @Transactional public UsuarioResponse actualizarMe(String name, UsuarioMeUpdateRequest r) {
        Usuario u = buscarPorUsername(name);
        if (r.nombre() != null && r.nombre().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre no puede quedar vacío");
        String emailAnterior = u.getEmail();
        String emailNuevo = r.email() == null ? emailAnterior : r.email().trim();
        if (emailNuevo.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El correo no puede quedar vacío");
        boolean cambiaCorreo = !emailNuevo.equalsIgnoreCase(emailAnterior);
        if (cambiaCorreo) {
            // La recuperación de contraseña llega al correo: cambiarlo exige la contraseña actual.
            if (r.passwordActual() == null || r.passwordActual().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MENSAJE_PASSWORD_REQUERIDA);
            if (!passwordEncoder.matches(r.passwordActual(), u.getPasswordHash()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MENSAJE_PASSWORD_INVALIDA);
            if (repository.existsByEmailIgnoreCaseAndUsuarioIdNot(emailNuevo, u.getUsuarioId()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, MENSAJE_CORREO_EN_USO);
        }
        Usuario.TipoCliente tipo = r.tipoCliente() != null ? r.tipoCliente() : u.getTipoCliente();
        String apellidos = r.apellidos() != null ? vacioANull(r.apellidos()) : u.getApellidos();
        // La regla de apellidos solo se revisa si se tocan el tipo o los apellidos: datos antiguos no bloquean otros cambios.
        if (r.tipoCliente() != null || r.apellidos() != null) validarTipoCliente(u.getRol(), tipo, apellidos);

        if (r.nombre() != null) u.setNombre(r.nombre().trim());
        u.setApellidos(apellidos);
        u.setEmail(emailNuevo);
        u.setTipoCliente(tipo);
        if (r.telefono() != null) u.setTelefono(vacioANull(r.telefono()));
        if (r.ubicacion() != null) u.setCiudad(ubicacionService.resolver(r.ubicacion()));
        UsuarioResponse respuesta = aRespuesta(repository.save(u));
        if (cambiaCorreo) {
            String nombre = u.getNombre(), nuevoEnmascarado = enmascarar(emailNuevo);
            despuesDelCommit(() -> emailService.enviarAvisoCambioCorreo(emailAnterior, nombre, nuevoEnmascarado));
        }
        return respuesta;
    }
    private static String vacioANull(String v) { return v.isBlank() ? null : v.trim(); }
    static String enmascarar(String email) {
        int at = email.indexOf('@');
        if (at <= 1) return "***" + email.substring(Math.max(at, 0));
        return email.charAt(0) + "***" + email.substring(at).toLowerCase(Locale.ROOT);
    }
    private static void despuesDelCommit(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { accion.run(); }
            });
        } else accion.run();
    }
    @Transactional public void cambiarPassword(Long id, CambioPasswordRequest r) { cambiarPassword(buscar(id), r); }
    @Transactional public void cambiarMiPassword(String name, CambioPasswordRequest r) { cambiarPassword(buscarPorUsername(name), r); }
    private void cambiarPassword(Usuario u, CambioPasswordRequest r) {
        if (!passwordEncoder.matches(r.passwordActual(), u.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña actual no es válida");
        u.setPasswordHash(passwordEncoder.encode(r.passwordNueva())); repository.save(u);
        refreshRepository.revokeAllByUsuarioId(u.getUsuarioId());          // RF-02 RN-4: cierra las sesiones abiertas
    }
    @Transactional public void cambiarBloqueo(Long id, boolean bloqueado) {
        Usuario u = buscar(id); u.setBloqueadoHasta(bloqueado ? OffsetDateTime.now().plusYears(100) : null);
        if (!bloqueado) u.setIntentosFallidos((short) 0); repository.save(u);
        if (bloqueado) refreshRepository.revokeAllByUsuarioId(u.getUsuarioId());   // RF-02 RN-4: lo saca de inmediato
    }
    @Transactional public void eliminar(Long id) {
        Usuario u = repository.findById(id).orElseThrow(this::notFound);
        String foto = u.getFotoKey();
        repository.deleteById(id);
        if (foto != null) despuesDelCommit(() -> avatares.borrarSilencioso(foto));   // RF-05 RN-10
    }
    private Usuario buscar(Long id) { return repository.findWithCiudadByUsuarioId(id).orElseThrow(this::notFound); }
    Usuario buscarPorUsername(String name) { return repository.findWithCiudadByUsernameIgnoreCase(name).orElseThrow(this::notFound); }
    private Ciudad ciudad(Long id) { return id == null ? null : ciudadRepository.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Ciudad no encontrada")); }
    private void validarUnicos(String username, String email, Long id) {
        username = username.trim(); email = email.trim();
        boolean un = id == null ? repository.existsByUsernameIgnoreCase(username) : repository.existsByUsernameIgnoreCaseAndUsuarioIdNot(username, id);
        boolean em = id == null ? repository.existsByEmailIgnoreCase(email) : repository.existsByEmailIgnoreCaseAndUsuarioIdNot(email, id);
        if (un || em) throw new ResponseStatusException(HttpStatus.CONFLICT, un ? "El username ya está registrado" : "El email ya está registrado");
    }
    private void validarTipoCliente(Usuario.Rol rol, Usuario.TipoCliente tipo, String apellidos) {
        if (tipo == Usuario.TipoCliente.PERSONA && (apellidos == null || apellidos.isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Los apellidos son obligatorios para una persona");
    }
    private ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"); }
    UsuarioResponse aRespuesta(Usuario u) {
        UsuarioResponse.CiudadResponse c = u.getCiudad() == null ? null : new UsuarioResponse.CiudadResponse(u.getCiudad().getCiudadId(), u.getCiudad().getNombre());
        return new UsuarioResponse(u.getUsuarioId(), u.getNombre(), u.getApellidos(), u.getUsername(), u.getEmail(),
                u.getRol(), u.getTipoCliente(), c, u.getTelefono(), u.getEstado(), u.getIntentosFallidos(), u.getBloqueadoHasta(), u.getFechaRegistro(),
                UbicacionService.aRespuesta(u.getCiudad()), avatares.url(u.getFotoKey()));
    }
}
