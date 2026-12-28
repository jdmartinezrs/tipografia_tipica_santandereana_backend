package com.miproyecto.backend.descarga.repository;

import com.miproyecto.backend.descarga.model.Descarga;
import java.util.List;
import org.springframework.data.repository.Repository;

/** RF-25 RN-13 · Solo permite agregar. */
public interface DescargaRepository extends Repository<Descarga, Long> {
    <S extends Descarga> List<S> saveAll(Iterable<S> registros);
}
