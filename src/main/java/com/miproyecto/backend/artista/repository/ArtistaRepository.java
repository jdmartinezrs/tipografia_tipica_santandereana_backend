package com.miproyecto.backend.artista.repository;

import com.miproyecto.backend.artista.model.Artista;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArtistaRepository extends JpaRepository<Artista, Long> {
    List<Artista> findAllByEstadoOrderByNombreAsc(Artista.Estado estado);
}
