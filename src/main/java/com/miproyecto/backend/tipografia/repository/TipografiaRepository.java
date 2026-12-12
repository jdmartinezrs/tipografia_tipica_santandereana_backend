package com.miproyecto.backend.tipografia.repository;

import com.miproyecto.backend.tipografia.model.Tipografia;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TipografiaRepository extends JpaRepository<Tipografia, Long> {
    boolean existsByArtista_ArtistaId(Long artistaId);
    boolean existsBySlug(String slug);

    @Override
    @EntityGraph(attributePaths = {"categoria", "artista"})
    List<Tipografia> findAll();

    @Override
    @EntityGraph(attributePaths = {"categoria", "artista"})
    Optional<Tipografia> findById(Long id);

    interface AdminListado {
        Long getId();
        String getNombre();
        String getSlug();
        String getArtista();
        String getCategoria();
        Tipografia.Estado getEstado();
        Long getTotalVariantes();
    }

    @Query(value = "select t.tipografia_id as id, t.nombre as nombre, t.slug as slug, a.nombre as artista, c.nombre as categoria, t.estado as estado, count(distinct v.variante_id) as totalVariantes " +
            "from tipografia t join artista a on a.artista_id=t.artista_id join categoria c on c.categoria_id=t.categoria_id left join variante v on v.tipografia_id=t.tipografia_id " +
            "where (:q is null or translate(lower(t.nombre), 'áéíóúüñ', 'aeiouun') like concat('%', :q, '%') escape '\\') " +
            "group by t.tipografia_id, t.nombre, t.slug, a.nombre, c.nombre, t.estado",
            countQuery = "select count(t.tipografia_id) from tipografia t where (:q is null or translate(lower(t.nombre), 'áéíóúüñ', 'aeiouun') like concat('%', :q, '%') escape '\\')",
            nativeQuery = true)
    Page<AdminListado> buscarAdmin(@Param("q") String q, Pageable pageable);
}
