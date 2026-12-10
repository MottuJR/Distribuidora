package com.distribuidora.compras.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Algo que llegó y no está en la recepción (no vino en el remito o no se leyó): bultos y/o unidades y su costo. */
public record RecibidoAManoRequest(@NotNull Long productoId, @Min(0) int bultos, @Min(0) int unidades,
                                   @DecimalMin(value = "0.01", message = "El costo tiene que ser mayor a 0") BigDecimal costoUnitario) {
}
