package com.miproyecto.backend.cupon.dto;

import com.miproyecto.backend.cupon.model.Cupon;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class CuponDtos {
    private CuponDtos() {}

    /** Sin patrón: un código mal escrito recibe la misma respuesta que uno que no existe (RN-9). */
    public record Aplicar(@NotBlank(message = "Escribe el código del cupón") @Size(max = 60, message = "Este código no es válido.") String codigo) {}

    public record Guardar(
            @NotNull(message = "Escribe el código") @Pattern(regexp = "\\s*[A-Za-z0-9-]{3,30}\\s*", message = "El código debe tener entre 3 y 30 letras, números o guiones") String codigo,
            @NotNull(message = "Elige el tipo de descuento") Cupon.Tipo tipo,
            @NotNull(message = "Escribe el valor del descuento") @DecimalMin(value = "0.01", message = "El descuento debe ser mayor que 0")
            @Digits(integer = 8, fraction = 2, message = "El valor del descuento no es válido") BigDecimal valor,
            @NotNull(message = "Elige la fecha de inicio") LocalDate inicio,
            LocalDate fin,
            @Min(value = 1, message = "El límite total debe ser de al menos 1") Integer limiteTotal,
            @Min(value = 1, message = "El límite por cliente debe ser de al menos 1") Integer limitePorCliente,
            @Size(max = 200, message = "Demasiadas fuentes para un cupón") List<@NotNull(message = "Fuente no válida") Long> tipografiaIds) {}

    public record Estado(@NotNull(message = "Indica si el cupón queda activo") Boolean activo) {}

    public enum Situacion { ACTIVO, INACTIVO, PROGRAMADO, VENCIDO, AGOTADO }
    public record Fuente(Long id, String nombre) {}
    public record Detalle(Long id, String codigo, Cupon.Tipo tipo, BigDecimal valor, LocalDate inicio, LocalDate fin, Integer limiteTotal,
            Integer limitePorCliente, boolean activo, Situacion situacion, long usos, List<Fuente> tipografias) {}
    public record Pagina(List<Detalle> items, int page, int size, long totalElements, int totalPages) {}
}
