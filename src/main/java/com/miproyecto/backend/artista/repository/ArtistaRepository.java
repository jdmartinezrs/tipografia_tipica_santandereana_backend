package com.miproyecto.backend.artista.repository;

import com.miproyecto.backend.artista.model.Artista;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ArtistaRepository extends JpaRepository<Artista, Long> {
    List<Artista> findAllByEstadoOrderByNombreAsc(Artista.Estado estado);
    Optional<Artista> findByArtistaIdAndEstado(Long artistaId, Artista.Estado estado);

    interface AdminListado {
        Long getId();
        String getNombre();
        String getPais();
        String getFotoUrl();
        Artista.Estado getEstado();
        Long getTotalFuentes();
    }

    /** RF-10 RN-5 · Búsqueda sin tildes, igual que en el catálogo. */
    String ADMIN_FILTRO = "where (cast(:q as text) is null or translate(lower(a.nombre), 'áéíóúüñàèìòù', 'aeiouunaeiou') " +
            "like concat('%', cast(:q as text), '%') escape '\\') ";

    @Query(value = "select a.artista_id as id, a.nombre as nombre, a.pais as pais, a.foto_url as fotoUrl, a.estado as estado, " +
            "(select count(*) from tipografia t where t.artista_id=a.artista_id) as totalFuentes " +
            "from artista a " + ADMIN_FILTRO + "order by a.fecha_registro desc, a.artista_id desc",
            countQuery = "select count(a.artista_id) from artista a " + ADMIN_FILTRO, nativeQuery = true)
    Page<AdminListado> buscarAdmin(@Param("q") String q, Pageable pageable);
}
