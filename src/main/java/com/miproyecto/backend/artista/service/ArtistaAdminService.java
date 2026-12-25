package com.miproyecto.backend.artista.service;

import com.miproyecto.backend.artista.dto.ArtistaAdminListadoResponse;
import com.miproyecto.backend.artista.dto.ArtistaAdminRequest;
import com.miproyecto.backend.artista.dto.ArtistaResponse;
import com.miproyecto.backend.artista.foto.FotoArtistaStorage;
import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.artista.repository.ArtistaRepository;
import com.miproyecto.backend.storage.LimpiezaTransaccional;
import com.miproyecto.backend.storage.StorageException;
import com.miproyecto.backend.usuario.foto.ImagenPerfil;
import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/** RF-10 · Gestión de artistas del panel de administración. */
@Service
@Transactional
public class ArtistaAdminService {
    private static final Logger log = LoggerFactory.getLogger(ArtistaAdminService.class);
    public static final String MENSAJE_STORAGE = "No se pudo guardar la foto. Inténtalo más tarde.";
    static final int LADO_FOTO = 512;
    private static final int MAX_PAGE_SIZE = 50;
    private final ArtistaRepository repository;
    private final FotoArtistaStorage fotos;

    public ArtistaAdminService(ArtistaRepository repository, FotoArtistaStorage fotos) {
        this.repository = repository;
        this.fotos = fotos;
    }

    @Transactional(readOnly = true)
    public ArtistaAdminListadoResponse listar(String q, int page, int size) {
        if (page < 0) throw invalida("page debe ser mayor o igual a 0");
        if (size < 1) throw invalida("size debe ser mayor que 0");
        var result = repository.buscarAdmin(normalizar(q), PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE)));
        var items = result.getContent().stream().map(a -> new ArtistaAdminListadoResponse.Item(a.getId(), a.getNombre(),
                a.getPais(), a.getFotoUrl(), a.getEstado(), a.getTotalFuentes())).toList();
        return new ArtistaAdminListadoResponse(items, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ArtistaResponse obtener(Long id) { return ArtistaResponse.de(buscar(id)); }

    /** {@code foto} es null si no se envió ninguna. */
    public ArtistaResponse crear(ArtistaAdminRequest request, byte[] foto) {
        return guardar(new Artista(), request, foto);
    }

    public ArtistaResponse actualizar(Long id, ArtistaAdminRequest request, byte[] foto) {
        return guardar(buscar(id), request, foto);
    }

    /** RN-10 · Inactivo, el catálogo deja de mostrar su perfil y sus fuentes; no se borra nada. */
    public ArtistaResponse cambiarEstado(Long id, Artista.Estado estado) {
        Artista artista = buscar(id);
        artista.setEstado(estado);
        return ArtistaResponse.de(repository.save(artista));
    }

    private ArtistaResponse guardar(Artista artista, ArtistaAdminRequest request, byte[] foto) {
        String anterior = artista.getFotoUrl();
        if (foto != null) {
            String nueva = subir(foto);                                     // si falla, el artista no cambia (RN-8)
            LimpiezaTransaccional.alTerminar(() -> fotos.borrarSilencioso(anterior), () -> fotos.borrarSilencioso(nueva));
            artista.setFotoUrl(nueva);
        } else if (Boolean.TRUE.equals(request.quitarFoto()) && anterior != null) {
            LimpiezaTransaccional.alTerminar(() -> fotos.borrarSilencioso(anterior), () -> {});
            artista.setFotoUrl(null);
        }
        artista.setNombre(request.nombre().trim());
        artista.setPais(request.pais().trim());
        artista.setBiografia(request.biografia() == null || request.biografia().isBlank() ? null : request.biografia().trim());
        return ArtistaResponse.de(repository.save(artista));
    }

    private String subir(byte[] foto) {
        ImagenPerfil.Resultado imagen = ImagenPerfil.procesar(foto, LADO_FOTO);   // valida antes de tocar Supabase
        try {
            return fotos.guardar("artistas/" + UUID.randomUUID() + "." + imagen.extension(), imagen.bytes(), imagen.contentType());
        } catch (StorageException | RestClientException e) {
            log.error("Supabase rechazó la foto de artista: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, MENSAJE_STORAGE, e);
        }
    }

    private Artista buscar(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Artista no encontrado"));
    }

    /** Minúsculas, sin tildes y con % y _ escapados, igual que translate() en la consulta. */
    static String normalizar(String q) {
        if (q == null || q.isBlank()) return null;
        String value = q.trim();
        if (value.length() > 100) throw invalida("q no puede superar 100 caracteres");
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static ResponseStatusException invalida(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
