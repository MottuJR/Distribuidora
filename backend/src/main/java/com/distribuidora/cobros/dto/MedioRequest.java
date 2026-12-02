package com.distribuidora.cobros.dto;

import com.distribuidora.cobros.TipoMedio;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** cuentaDestinoId es obligatoria para las transferencias. */
public record MedioRequest(@NotNull TipoMedio tipo, @NotNull @DecimalMin(value = "0.01") BigDecimal monto,
                           Long cuentaDestinoId) {
}
