package com.miproyecto.backend.cupon.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/** RF-19 · Los límites y la fecha final nulos significan "sin límite". */
@Entity
@Table(name = "cupon")
public class Cupon {
    public enum Tipo { PORCENTAJE, FIJO }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "cupon_id") private Long cuponId;
    @Column(name = "codigo", nullable = false, length = 30, unique = true, updatable = false) private String codigo;
    @Enumerated(EnumType.STRING) @Column(name = "tipo", nullable = false, length = 10) private Tipo tipo;
    @Column(name = "valor", nullable = false, precision = 12, scale = 2) private BigDecimal valor;
    @Column(name = "fecha_inicio", nullable = false) private LocalDate inicio;
    @Column(name = "fecha_fin") private LocalDate fin;
    @Column(name = "limite_total") private Integer limiteTotal;
    @Column(name = "limite_por_cliente") private Integer limitePorCliente;
    @Column(name = "activo", nullable = false) private boolean activo = true;
    /** Vacío = todo el carrito. */
    @ElementCollection @CollectionTable(name = "cupon_tipografia", joinColumns = @JoinColumn(name = "cupon_id"))
    @Column(name = "tipografia_id", nullable = false) private Set<Long> tipografiaIds = new HashSet<>();

    protected Cupon() {}
    public Cupon(String codigo) { this.codigo = codigo; }

    public void definir(Tipo tipo, BigDecimal valor, LocalDate inicio, LocalDate fin, Integer limiteTotal, Integer limitePorCliente, Set<Long> tipografiaIds) {
        this.tipo = tipo; this.valor = valor; this.inicio = inicio; this.fin = fin;
        this.limiteTotal = limiteTotal; this.limitePorCliente = limitePorCliente;
        this.tipografiaIds.retainAll(tipografiaIds);
        this.tipografiaIds.addAll(tipografiaIds);
    }

    public boolean aplicaA(Long tipografiaId) { return tipografiaIds.isEmpty() || tipografiaIds.contains(tipografiaId); }
    public Long getCuponId() { return cuponId; }
    public String getCodigo() { return codigo; }
    public Tipo getTipo() { return tipo; }
    public BigDecimal getValor() { return valor; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFin() { return fin; }
    public Integer getLimiteTotal() { return limiteTotal; }
    public Integer getLimitePorCliente() { return limitePorCliente; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean v) { activo = v; }
    public Set<Long> getTipografiaIds() { return tipografiaIds; }
}
