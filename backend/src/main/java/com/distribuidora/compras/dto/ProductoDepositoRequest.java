package com.distribuidora.compras.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Un producto de una compra para el depósito: bultos, unidades sueltas y costo por unidad (null = el del producto). */
public record ProductoDepositoRequest(
        @NotNull Long productoId,
        @Min(0) int bultos,
        @Min(0) Integer unidades,
        @DecimalMin(value = "0.01", message = "El costo tiene que ser mayor a 0") BigDecimal costoUnitario
) {
}
