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

    @EntityGraph(attributePaths = {"categoria", "artista"})
    Optional<Tipografia> findBySlugAndEstado(String slug, Tipografia.Estado estado);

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

    interface CatalogoListado {
        Long getId();
        String getNombre();
        String getSlug();
        String getArtista();
        String getCategoria();
        java.math.BigDecimal getPrecioDesde();
        String getPreviewUrl();
        Long getTotalVariantes();
    }

    @Query(value = "select t.tipografia_id as id, t.nombre as nombre, t.slug as slug, a.nombre as artista, c.nombre as categoria, " +
            "min(v.precio) as precioDesde, " +
            "(select vp.preview_url from variante vp join peso pp on pp.peso_id=vp.peso_id where vp.tipografia_id=t.tipografia_id and vp.preview_url is not null " +
            "order by case when vp.estilo='NORMAL' and pp.grosor=400 then 0 when vp.estilo='NORMAL' then 1 else 2 end, abs(pp.grosor-400), vp.variante_id limit 1) as previewUrl, " +
            "count(distinct v.variante_id) as totalVariantes " +
            "from tipografia t join artista a on a.artista_id=t.artista_id join categoria c on c.categoria_id=t.categoria_id " +
            "join variante v on v.tipografia_id=t.tipografia_id " +
            "where t.estado='PUBLICADA' and a.estado='ACTIVO' and c.estado='ACTIVA' and exists (select 1 from variante pv where pv.tipografia_id=t.tipografia_id and pv.preview_url is not null) " +
            "and (:q is null or lower(t.nombre) like concat('%', :q, '%') escape '\\') " +
            "group by t.tipografia_id, t.nombre, t.slug, a.nombre, c.nombre",
            countQuery = "select count(t.tipografia_id) from tipografia t join artista a on a.artista_id=t.artista_id join categoria c on c.categoria_id=t.categoria_id " +
                    "where t.estado='PUBLICADA' and a.estado='ACTIVO' and c.estado='ACTIVA' and exists (select 1 from variante v where v.tipografia_id=t.tipografia_id and v.preview_url is not null) " +
                    "and (:q is null or lower(t.nombre) like concat('%', :q, '%') escape '\\')",
            nativeQuery = true)
    Page<CatalogoListado> buscarCatalogo(@Param("q") String q, Pageable pageable);
}
