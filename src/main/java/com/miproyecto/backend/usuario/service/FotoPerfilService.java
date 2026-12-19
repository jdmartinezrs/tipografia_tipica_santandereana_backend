package com.miproyecto.backend.usuario.service;

import com.miproyecto.backend.storage.StorageException;
import com.miproyecto.backend.usuario.dto.UsuarioResponse;
import com.miproyecto.backend.usuario.foto.AvatarStorage;
import com.miproyecto.backend.usuario.foto.ImagenPerfil;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/** RF-05 · Subir, cambiar y quitar la foto de perfil del usuario autenticado. */
@Service
public class FotoPerfilService {
    public static final String MENSAJE_STORAGE = "No se pudo guardar la foto. Inténtalo más tarde.";
    private final UsuarioRepository repository;
    private final UsuarioService usuarioService;
    private final AvatarStorage avatares;

    public FotoPerfilService(UsuarioRepository repository, UsuarioService usuarioService, AvatarStorage avatares) {
        this.repository = repository;
        this.usuarioService = usuarioService;
        this.avatares = avatares;
    }

    @Transactional public UsuarioResponse subir(String username, byte[] archivo) {
        Usuario u = usuarioService.buscarPorUsername(username);
        ImagenPerfil.Resultado imagen = ImagenPerfil.procesar(archivo);          // valida antes de tocar Supabase
        String nueva = "usuarios/" + u.getUsuarioId() + "/" + UUID.randomUUID() + "." + imagen.extension();
        try {
            avatares.guardar(nueva, imagen.bytes(), imagen.contentType());
        } catch (StorageException | org.springframework.web.client.RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, MENSAJE_STORAGE, e);
        }
        String anterior = u.getFotoKey();
        u.setFotoKey(nueva);
        UsuarioResponse respuesta = usuarioService.aRespuesta(repository.save(u));
        alTerminar(() -> avatares.borrarSilencioso(anterior), () -> avatares.borrarSilencioso(nueva));
        return respuesta;
    }

    @Transactional public UsuarioResponse quitar(String username) {
        Usuario u = usuarioService.buscarPorUsername(username);
        String anterior = u.getFotoKey();
        if (anterior == null) return usuarioService.aRespuesta(u);
        u.setFotoKey(null);
        UsuarioResponse respuesta = usuarioService.aRespuesta(repository.save(u));
        alTerminar(() -> avatares.borrarSilencioso(anterior), () -> {});
        return respuesta;
    }

    /** Tras confirmar se borra lo que ya no se usa; si la transacción se revierte, se borra lo recién subido. */
    private static void alTerminar(Runnable siConfirma, Runnable siRevierte) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) { siConfirma.run(); return; }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) siConfirma.run(); else siRevierte.run();
            }
        });
    }
}
