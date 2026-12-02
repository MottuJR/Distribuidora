package com.distribuidora.gastos.dto;

import com.distribuidora.gastos.MedioGasto;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GastoRequest(
        @NotNull LocalDate fecha,
        @NotNull Long categoriaId,
        @NotBlank @Size(max = 300) String descripcion,
        @NotNull @DecimalMin(value = "0.01") BigDecimal monto,
        @NotNull MedioGasto medio,
        Long cuentaId
) {
}
