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

    /** Las recién agregadas primero; el id desempata las creadas a la vez. */
    String RECIENTES_PRIMERO = "order by t.fecha_creacion desc, t.tipografia_id desc";

    @Query(value = "select t.tipografia_id as id, t.nombre as nombre, t.slug as slug, a.nombre as artista, c.nombre as categoria, t.estado as estado, count(distinct v.variante_id) as totalVariantes " +
            "from tipografia t join artista a on a.artista_id=t.artista_id join categoria c on c.categoria_id=t.categoria_id left join variante v on v.tipografia_id=t.tipografia_id " +
            "where (:q is null or translate(lower(t.nombre), 'áéíóúüñ', 'aeiouun') like concat('%', :q, '%') escape '\\') " +
            "group by t.tipografia_id, t.nombre, t.slug, a.nombre, c.nombre, t.estado, t.fecha_creacion " + RECIENTES_PRIMERO,
            countQuery = "select count(t.tipografia_id) from tipografia t where (:q is null or translate(lower(t.nombre), 'áéíóúüñ', 'aeiouun') like concat('%', :q, '%') escape '\\')",
            nativeQuery = true)
    Page<AdminListado> buscarAdmin(@Param("q") String q, Pageable pageable);

    interface CatalogoListado {
        Long getId();
        String getNombre();
        String getSlug();
        Long getArtistaId();
        String getArtista();
        String getCategoria();
        java.math.BigDecimal getPrecioDesde();
        String getPreviewUrl();
        Long getTotalVariantes();
    }

    /** RF-07 RN-2 · Fuentes visibles en el catálogo: publicadas, artista y categoría activos, con vista previa. */
    String CATALOGO_VISIBLE = "t.estado='PUBLICADA' and a.estado='ACTIVO' and c.estado='ACTIVA' " +
            "and exists (select 1 from variante pv where pv.tipografia_id=t.tipografia_id and pv.preview_url is not null) ";
    /** RF-07 RN-3 a RN-5 · Búsqueda sin tildes y filtros combinables; el precio se compara con el "desde" de la fuente. */
    String CATALOGO_FILTROS =
            "and (cast(:q as text) is null or translate(lower(t.nombre), 'áéíóúüñàèìòù', 'aeiouunaeiou') like concat('%', cast(:q as text), '%') escape '\\') " +
            "and (cast(:categoriaId as bigint) is null or t.categoria_id = cast(:categoriaId as bigint)) " +
            "and (cast(:artistaId as bigint) is null or t.artista_id = cast(:artistaId as bigint)) " +
            "and (cast(:precioMin as numeric) is null or case when t.gratuita then 0 else (select min(pm.precio) from variante pm where pm.tipografia_id=t.tipografia_id) end >= cast(:precioMin as numeric)) " +
            "and (cast(:precioMax as numeric) is null or case when t.gratuita then 0 else (select min(px.precio) from variante px where px.tipografia_id=t.tipografia_id) end <= cast(:precioMax as numeric)) ";
    String CATALOGO_FROM = "from tipografia t join artista a on a.artista_id=t.artista_id join categoria c on c.categoria_id=t.categoria_id ";

    @Query(value = "select t.tipografia_id as id, t.nombre as nombre, t.slug as slug, a.artista_id as artistaId, a.nombre as artista, c.nombre as categoria, " +
            "case when t.gratuita then 0 else min(v.precio) end as precioDesde, " +
            "(select vp.preview_url from variante vp join peso pp on pp.peso_id=vp.peso_id where vp.tipografia_id=t.tipografia_id and vp.preview_url is not null " +
            "order by case when vp.estilo='NORMAL' and pp.grosor=400 then 0 when vp.estilo='NORMAL' then 1 else 2 end, abs(pp.grosor-400), vp.variante_id limit 1) as previewUrl, " +
            "count(distinct v.variante_id) as totalVariantes " +
            CATALOGO_FROM + "join variante v on v.tipografia_id=t.tipografia_id " +
            "where " + CATALOGO_VISIBLE + CATALOGO_FILTROS +
            "group by t.tipografia_id, t.nombre, t.slug, t.gratuita, a.artista_id, a.nombre, c.nombre, t.fecha_creacion " + RECIENTES_PRIMERO,
            countQuery = "select count(t.tipografia_id) " + CATALOGO_FROM + "where " + CATALOGO_VISIBLE + CATALOGO_FILTROS,
            nativeQuery = true)
    Page<CatalogoListado> buscarCatalogo(@Param("q") String q, @Param("categoriaId") Long categoriaId, @Param("artistaId") Long artistaId,
            @Param("precioMin") java.math.BigDecimal precioMin, @Param("precioMax") java.math.BigDecimal precioMax, Pageable pageable);

    interface OpcionFiltro { Long getId(); String getNombre(); }
    interface RangoPrecio { java.math.BigDecimal getMinimo(); java.math.BigDecimal getMaximo(); }

    @Query(value = "select distinct c.categoria_id as id, c.nombre as nombre " + CATALOGO_FROM + "where " + CATALOGO_VISIBLE + "order by c.nombre",
            nativeQuery = true)
    List<OpcionFiltro> categoriasDelCatalogo();

    @Query(value = "select distinct a.artista_id as id, a.nombre as nombre " + CATALOGO_FROM + "where " + CATALOGO_VISIBLE + "order by a.nombre",
            nativeQuery = true)
    List<OpcionFiltro> artistasDelCatalogo();

    @Query(value = "select min(x.desde) as minimo, max(x.desde) as maximo from (select case when t.gratuita then 0 else min(v.precio) end as desde " + CATALOGO_FROM +
            "join variante v on v.tipografia_id=t.tipografia_id where " + CATALOGO_VISIBLE + "group by t.tipografia_id, t.gratuita) x",
            nativeQuery = true)
    RangoPrecio rangoPrecioDelCatalogo();
}
