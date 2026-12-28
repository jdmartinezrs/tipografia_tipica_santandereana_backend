package com.miproyecto.backend.cupon.service;

import com.miproyecto.backend.compra.repository.CompraRepository;
import com.miproyecto.backend.cupon.dto.CuponDtos.*;
import com.miproyecto.backend.cupon.model.Cupon;
import com.miproyecto.backend.cupon.repository.CuponRepository;
import com.miproyecto.backend.tipografia.model.Tipografia;
import com.miproyecto.backend.tipografia.repository.TipografiaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** RF-19 RN-13 · Gestión de cupones. */
@Service
@Transactional
public class CuponAdminService {
    private final CuponRepository cupones;
    private final CompraRepository compras;
    private final TipografiaRepository tipografias;

    public CuponAdminService(CuponRepository cupones, CompraRepository compras, TipografiaRepository tipografias) {
        this.cupones = cupones; this.compras = compras; this.tipografias = tipografias;
    }

    @Transactional(readOnly = true)
    public Pagina listar(String q, int page, int size) {
        if (page < 0 || size < 1) throw error(HttpStatus.BAD_REQUEST, "La página pedida no es válida");
        Page<Cupon> p = cupones.findAllByCodigoContainingOrderByCuponIdDesc(CuponService.normalizar(q == null ? "" : q), PageRequest.of(page, Math.min(size, 50)));
        return new Pagina(detalles(p.getContent()), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    public Detalle crear(Guardar r) {
        String codigo = CuponService.normalizar(r.codigo());
        if (cupones.existsByCodigo(codigo)) throw error(HttpStatus.CONFLICT, "Ya existe un cupón con ese código");
        Cupon c = new Cupon(codigo);
        definir(c, r);
        return detalles(List.of(cupones.saveAndFlush(c))).get(0);
    }

    public Detalle editar(Long id, Guardar r) {
        Cupon c = buscar(id);
        if (!c.getCodigo().equals(CuponService.normalizar(r.codigo())))
            throw error(HttpStatus.BAD_REQUEST, "El código no se puede cambiar. Crea otro cupón.");
        definir(c, r);
        return detalles(List.of(c)).get(0);
    }

    public Detalle cambiarEstado(Long id, boolean activo) {
        Cupon c = buscar(id);
        c.setActivo(activo);
        return detalles(List.of(c)).get(0);
    }

    private Cupon buscar(Long id) { return cupones.bloquear(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Cupón no encontrado")); }

    private void definir(Cupon c, Guardar r) {
        if (r.tipo() == Cupon.Tipo.PORCENTAJE && r.valor().compareTo(BigDecimal.valueOf(100)) > 0)
            throw error(HttpStatus.BAD_REQUEST, "El porcentaje no puede ser mayor que 100");
        if (r.tipo() == Cupon.Tipo.FIJO && r.valor().stripTrailingZeros().scale() > 0)
            throw error(HttpStatus.BAD_REQUEST, "El valor fijo debe ir en pesos, sin decimales");
        if (r.fin() != null && r.fin().isBefore(r.inicio()))
            throw error(HttpStatus.BAD_REQUEST, "La fecha final no puede ser anterior a la de inicio");
        Set<Long> fuentes = r.tipografiaIds() == null ? Set.of() : new HashSet<>(r.tipografiaIds());
        if (tipografias.findAllById(fuentes).size() != fuentes.size()) throw error(HttpStatus.BAD_REQUEST, "Una de las fuentes elegidas ya no existe");
        c.definir(r.tipo(), r.valor(), r.inicio(), r.fin(), r.limiteTotal(), r.limitePorCliente(), fuentes);
    }

    private List<Detalle> detalles(List<Cupon> lista) {
        if (lista.isEmpty()) return List.of();
        Map<Long, Long> usos = compras.usosPagados(lista.stream().map(Cupon::getCuponId).toList()).stream()
                .collect(Collectors.toMap(f -> (Long) f[0], f -> (Long) f[1]));
        Map<Long, String> nombres = tipografias.findAllById(lista.stream().flatMap(c -> c.getTipografiaIds().stream()).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Tipografia::getTipografiaId, Tipografia::getNombre));
        return lista.stream().map(c -> {
            long n = usos.getOrDefault(c.getCuponId(), 0L);
            return new Detalle(c.getCuponId(), c.getCodigo(), c.getTipo(), c.getValor(), c.getInicio(), c.getFin(), c.getLimiteTotal(),
                    c.getLimitePorCliente(), c.isActivo(), situacion(c, n), n, c.getTipografiaIds().stream()
                    .map(id -> new Fuente(id, nombres.get(id))).sorted(Comparator.comparing(Fuente::nombre)).toList());
        }).toList();
    }

    private static Situacion situacion(Cupon c, long usos) {
        LocalDate hoy = LocalDate.now(CuponService.COLOMBIA);
        if (!c.isActivo()) return Situacion.INACTIVO;
        if (c.getFin() != null && hoy.isAfter(c.getFin())) return Situacion.VENCIDO;
        if (c.getLimiteTotal() != null && usos >= c.getLimiteTotal()) return Situacion.AGOTADO;
        return hoy.isBefore(c.getInicio()) ? Situacion.PROGRAMADO : Situacion.ACTIVO;
    }

    private static ResponseStatusException error(HttpStatus status, String mensaje) { return new ResponseStatusException(status, mensaje); }
}
