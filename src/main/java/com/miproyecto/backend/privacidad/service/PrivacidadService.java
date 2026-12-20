package com.miproyecto.backend.privacidad.service;

import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import com.miproyecto.backend.privacidad.dto.PrivacidadDtos.*;
import com.miproyecto.backend.privacidad.model.Consentimiento;
import com.miproyecto.backend.privacidad.repository.ConsentimientoRepository;
import com.miproyecto.backend.usuario.dto.UsuarioCreateRequest;
import com.miproyecto.backend.usuario.dto.UsuarioResponse;
import com.miproyecto.backend.usuario.foto.AvatarStorage;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import com.miproyecto.backend.usuario.service.UsuarioService;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/** RNF-01 · Autorización del tratamiento de datos y derechos del titular (Ley 1581 de 2012). */
@Service
@Transactional(readOnly = true)
public class PrivacidadService {
    public static final String MENSAJE_ACEPTAR_REQUERIDO = "Debes aceptar la Política de tratamiento de datos personales.";
    public static final String MENSAJE_VERSION_DISTINTA = "La política cambió. Recarga la página para leer la versión vigente.";
    public static final String MENSAJE_PASSWORD_INVALIDA = "La contraseña no es válida.";
    public static final String NOMBRE_ANONIMO = "Usuario eliminado";

    private final ConsentimientoRepository consentimientos;
    private final UsuarioRepository usuarios;
    private final UsuarioService usuarioService;
    private final PoliticaTratamiento politica;
    private final PasswordEncoder passwordEncoder;
    private final AvatarStorage avatares;
    private final RefreshTokenRepository refreshRepository;

    public PrivacidadService(ConsentimientoRepository consentimientos, UsuarioRepository usuarios, UsuarioService usuarioService,
            PoliticaTratamiento politica, PasswordEncoder passwordEncoder, AvatarStorage avatares, RefreshTokenRepository refreshRepository) {
        this.consentimientos = consentimientos; this.usuarios = usuarios; this.usuarioService = usuarioService;
        this.politica = politica; this.passwordEncoder = passwordEncoder; this.avatares = avatares;
        this.refreshRepository = refreshRepository;
    }

    /** RN-1, RN-2 · Registro con la prueba de la autorización, en la misma transacción. */
    @Transactional
    public UsuarioResponse registrar(UsuarioCreateRequest r, boolean admin, Origen origen) {
        boolean acepta = Boolean.TRUE.equals(r.aceptaTratamiento());
        if (!admin && !acepta) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MENSAJE_ACEPTAR_REQUERIDO);
        UsuarioResponse creado = usuarioService.crear(r, admin);
        // Si lo crea un administrador, la autorización la da el titular al entrar por primera vez (RN-4).
        if (!admin) {
            Usuario u = usuarios.getReferenceById(creado.usuarioId());
            guardar(u, Consentimiento.Tipo.TRATAMIENTO, true, origen);
            // El formulario de registro ya no ofrece marketing: solo se guarda si alguien lo envía explícitamente.
            if (Boolean.TRUE.equals(r.aceptaMarketing())) guardar(u, Consentimiento.Tipo.MARKETING, true, origen);
        }
        return creado;
    }

    public PrivacidadResponse estado(String username) { return estado(usuario(username)); }

    /** RN-4, RN-5 · Acepta la versión vigente; otra versión se rechaza. */
    @Transactional
    public PrivacidadResponse aceptar(String username, AceptarPoliticaRequest r, Origen origen) {
        if (!politica.version().equals(r.version().trim()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, MENSAJE_VERSION_DISTINTA);
        Usuario u = usuario(username);
        if (estado(u).requiereAceptar()) guardar(u, Consentimiento.Tipo.TRATAMIENTO, true, origen);
        return estado(u);
    }

    /** RN-6 · Autorización opcional de marketing. */
    @Transactional
    public PrivacidadResponse marketing(String username, boolean acepta, Origen origen) {
        Usuario u = usuario(username);
        if (estado(u).marketing() != acepta) guardar(u, Consentimiento.Tipo.MARKETING, acepta, origen);
        return estado(u);
    }

    /** RN-7 · Derecho a conocer: perfil y autorizaciones del titular. */
    public Map<String, Object> exportar(String username) {
        Usuario u = usuario(username);
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("fechaExportacion", OffsetDateTime.now());
        datos.put("perfil", usuarioService.obtenerPorUsername(u.getUsername()));
        datos.put("autorizaciones", consentimientos.findByUsuarioUsuarioIdOrderByFechaDescConsentimientoIdDesc(u.getUsuarioId())
                .stream().map(c -> Map.of("tipo", c.getTipo(), "versionPolitica", c.getVersionPolitica(), "aceptado", c.isAceptado(),
                        "fecha", c.getFecha(), "ip", String.valueOf(c.getIp()), "navegador", String.valueOf(c.getUserAgent()))).toList());
        return datos;
    }

    /** RN-8, RN-9, RN-10 · Suprimir: borra la cuenta, o la anonimiza si tiene compras o descargas. */
    @Transactional
    public void eliminarCuenta(String username, String password, Origen origen) {
        Usuario u = usuario(username);
        if (!passwordEncoder.matches(password, u.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MENSAJE_PASSWORD_INVALIDA);
        String foto = u.getFotoKey();
        refreshRepository.revokeAllByUsuarioId(u.getUsuarioId());
        if (usuarios.tieneCompras(u.getUsuarioId()) || usuarios.tieneDescargas(u.getUsuarioId())) {
            guardar(u, Consentimiento.Tipo.TRATAMIENTO, false, origen);
            guardar(u, Consentimiento.Tipo.MARKETING, false, origen);
            anonimizar(u);
            usuarios.save(u);
        } else {
            usuarios.delete(u);                                   // en cascada: sesiones, recuperaciones y autorizaciones
        }
        if (foto != null) despuesDelCommit(() -> avatares.borrarSilencioso(foto));
    }

    private void anonimizar(Usuario u) {
        String marca = "eliminado-" + UUID.randomUUID().toString().substring(0, 12);
        u.setNombre(NOMBRE_ANONIMO);
        u.setApellidos(null);
        u.setUsername(marca);
        u.setEmail(marca + "@eliminado.invalid");
        u.setTelefono(null);
        u.setCiudad(null);
        u.setFotoKey(null);
        u.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        u.setEstado(Usuario.Estado.INACTIVO);
    }

    private PrivacidadResponse estado(Usuario u) {
        Optional<Consentimiento> tratamiento = ultimo(u, Consentimiento.Tipo.TRATAMIENTO);
        boolean vigente = tratamiento.filter(Consentimiento::isAceptado)
                .filter(c -> c.getVersionPolitica().equals(politica.version())).isPresent();
        Optional<Consentimiento> aceptada = tratamiento.filter(Consentimiento::isAceptado);
        boolean marketing = ultimo(u, Consentimiento.Tipo.MARKETING).map(Consentimiento::isAceptado).orElse(false);
        return new PrivacidadResponse(politica.version(),
                aceptada.map(Consentimiento::getVersionPolitica).orElse(null),
                aceptada.map(Consentimiento::getFecha).orElse(null),
                !vigente, marketing,
                consentimientos.findByUsuarioUsuarioIdOrderByFechaDescConsentimientoIdDesc(u.getUsuarioId())
                        .stream().map(ConsentimientoResponse::de).toList());
    }

    private Optional<Consentimiento> ultimo(Usuario u, Consentimiento.Tipo tipo) {
        return consentimientos.findFirstByUsuarioUsuarioIdAndTipoOrderByFechaDescConsentimientoIdDesc(u.getUsuarioId(), tipo);
    }

    private void guardar(Usuario u, Consentimiento.Tipo tipo, boolean aceptado, Origen origen) {
        consentimientos.save(new Consentimiento(u, tipo, politica.version(), aceptado,
                origen == null ? null : origen.ip(), origen == null ? null : origen.userAgent()));
    }

    private Usuario usuario(String username) {
        return usuarios.findWithCiudadByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }

    private static void despuesDelCommit(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { accion.run(); }
            });
        } else accion.run();
    }
}
