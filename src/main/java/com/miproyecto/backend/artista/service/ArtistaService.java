package com.miproyecto.backend.artista.service;

import com.miproyecto.backend.artista.dto.ArtistaPerfilResponse;
import com.miproyecto.backend.artista.dto.ArtistaRequest;
import com.miproyecto.backend.artista.dto.ArtistaResponse;
import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.artista.repository.ArtistaRepository;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ArtistaService {
    private final ArtistaRepository repository;
    private final TipografiaRepository tipografiaRepository;

    public ArtistaService(ArtistaRepository repository, TipografiaRepository tipografiaRepository) {
        this.repository = repository;
        this.tipografiaRepository = tipografiaRepository;
    }

    /** RF-10 RN-1 · Perfil público: solo artistas activos. */
    public ArtistaPerfilResponse perfil(Long id) {
        return repository.findByArtistaIdAndEstado(id, Artista.Estado.ACTIVO)
                .map(a -> new ArtistaPerfilResponse(a.getArtistaId(), a.getNombre(), a.getPais(), a.getBiografia(), a.getFotoUrl()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No encontramos este artista"));
    }

    /** RF-10 RN-11 · Las lecturas públicas no exponen artistas inactivos. */
    public List<ArtistaResponse> listarTodos() {
        return repository.findAllByEstadoOrderByNombreAsc(Artista.Estado.ACTIVO).stream().map(ArtistaResponse::de).toList();
    }

    public ArtistaResponse obtenerPorId(Long id) {
        return repository.findByArtistaIdAndEstado(id, Artista.Estado.ACTIVO).map(ArtistaResponse::de)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Artista no encontrado"));
    }

    @Transactional
    public ArtistaResponse crear(ArtistaRequest request) {
        Artista artista = new Artista();
        aplicar(request, artista);
        return ArtistaResponse.de(repository.save(artista));
    }

    @Transactional
    public ArtistaResponse actualizar(Long id, ArtistaRequest request) {
        Artista artista = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Artista no encontrado"));
        aplicar(request, artista);
        return ArtistaResponse.de(repository.save(artista));
    }

    @Transactional
    public void eliminar(Long id) {
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Artista no encontrado");
        }
        if (tipografiaRepository.existsByArtista_ArtistaId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar el artista porque tiene tipografías asociadas");
        }
        repository.deleteById(id);
    }

    private void aplicar(ArtistaRequest request, Artista artista) {
        artista.setNombre(request.nombre());
        artista.setPais(request.pais());
        artista.setBiografia(request.biografia());
        artista.setFotoUrl(request.fotoUrl());
        artista.setEstado(request.estado() == null ? Artista.Estado.ACTIVO : request.estado());
    }
}
