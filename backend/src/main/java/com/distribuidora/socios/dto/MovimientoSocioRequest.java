package com.distribuidora.socios.dto;

import com.distribuidora.socios.MovimientoSocio;
import com.distribuidora.socios.TipoMovimientoSocio;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MovimientoSocioRequest(
        @NotNull @PastOrPresent LocalDate fecha,
        @NotNull TipoMovimientoSocio tipo,
        @NotNull MovimientoSocio.Medio medio,
        @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal monto,
        @Size(max = 300) String detalle
) {
}
