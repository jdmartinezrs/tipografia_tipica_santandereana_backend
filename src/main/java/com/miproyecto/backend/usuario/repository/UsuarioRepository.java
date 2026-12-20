package com.miproyecto.backend.usuario.repository;

import com.miproyecto.backend.usuario.model.Usuario;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCaseAndUsuarioIdNot(String username, Long usuarioId);
    boolean existsByEmailIgnoreCaseAndUsuarioIdNot(String email, Long usuarioId);
    Optional<Usuario> findByUsernameIgnoreCase(String username);
    /** RF-02 · Bloqueo de fila para contar los intentos de login simultáneos sin perder ninguno. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from Usuario u where lower(u.username) = lower(:username)")
    Optional<Usuario> findForUpdateByUsername(@org.springframework.data.repository.query.Param("username") String username);
    Optional<Usuario> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = {"ciudad", "ciudad.departamento", "ciudad.departamento.pais"})
    Optional<Usuario> findWithCiudadByUsuarioId(Long usuarioId);

    @EntityGraph(attributePaths = {"ciudad", "ciudad.departamento", "ciudad.departamento.pais"})
    Optional<Usuario> findWithCiudadByUsernameIgnoreCase(String username);

    @EntityGraph(attributePaths = "ciudad")
    Page<Usuario> findAllBy(Pageable pageable);
    /** RNF-01 RN-9 · Con compras o descargas la cuenta se anonimiza en vez de borrarse. */
    @org.springframework.data.jpa.repository.Query("select count(c) > 0 from Compra c where c.usuario.usuarioId = :id")
    boolean tieneCompras(Long id);
    @org.springframework.data.jpa.repository.Query("select count(d) > 0 from Descarga d where d.usuario.usuarioId = :id")
    boolean tieneDescargas(Long id);
}
