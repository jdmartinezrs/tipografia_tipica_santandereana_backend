package com.miproyecto.backend.carrito.dto;

import com.miproyecto.backend.tipografia.dto.CatalogoDetalleResponse.LicenciaOpcion;
import java.math.BigDecimal;
import java.util.List;

/** RF-12 a RF-15 · Carrito calculado con los precios vigentes. */
public record CarritoResponse(List<Item> items, List<Sugerencia> sugerencias, Resumen resumen, List<LicenciaOpcion> licencias,
        CuponAplicado cupon) {
    public enum Tipo { PESO, FAMILIA }

    public record Peso(Long id, String peso, Short grosor, String estilo, String previewUrl) {}

    /** {@code aviso} no nulo = no se puede comprar y no suma. {@code subtotal} no resta el {@code descuento} del cupón. {@code precioAnterior} solo si la familia ahorra. */
    public record Item(Long id, Tipo tipo, Long tipografiaId, String nombre, String slug, String artista,
            List<Peso> pesos, List<String> formatos, Long licenciaId, BigDecimal precioBase, BigDecimal precioAnterior,
            int porcentajeAhorro, BigDecimal precioLicencia, BigDecimal subtotal, BigDecimal descuento, String aviso) {
        public Item conDescuento(BigDecimal d) {
            return new Item(id, tipo, tipografiaId, nombre, slug, artista, pesos, formatos, licenciaId, precioBase, precioAnterior,
                    porcentajeAhorro, precioLicencia, subtotal, d, aviso);
        }
    }

    /** RF-19 · {@code aviso} no nulo = sigue puesto, pero no descuenta. */
    public record CuponAplicado(Long id, String codigo, String descripcion, String aviso) {}

    /** RF-14 · Los totales incluyen licencias; {@code licenciaId} es la que tomaría la familia (RN-7). */
    public record Sugerencia(Long tipografiaId, String nombre, int pesosElegidos, int pesosFamilia, Long licenciaId,
            BigDecimal totalPesos, BigDecimal totalFamilia, BigDecimal ahorro) {}

    public record Resumen(int fuentes, BigDecimal productos, BigDecimal licencias, BigDecimal ahorro, BigDecimal descuento, BigDecimal total) {}
}
