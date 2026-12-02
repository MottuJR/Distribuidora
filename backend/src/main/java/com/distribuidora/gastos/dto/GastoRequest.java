package com.distribuidora.gastos.dto;

import com.distribuidora.gastos.MedioGasto;
import com.distribuidora.gastos.TipoPago;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * En las categorías de sueldo van el empleado y si es sueldo o adelanto. consumoIds son los consumos
 * pendientes del empleado que se le descuentan en este pago (solo al crear).
 */
public record GastoRequest(
        @NotNull LocalDate fecha,
        @NotNull Long categoriaId,
        @NotBlank @Size(max = 300) String descripcion,
        @NotNull @DecimalMin(value = "0.01") BigDecimal monto,
        @NotNull MedioGasto medio,
        Long cuentaId,
        Long empleadoId,
        TipoPago tipoPago,
        List<Long> consumoIds
) {
}
