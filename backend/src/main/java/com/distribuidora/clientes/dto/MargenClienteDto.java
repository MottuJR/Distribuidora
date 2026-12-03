package com.distribuidora.clientes.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Un margen especial del cliente: en la respuesta viene también el nombre del proveedor. */
public record MargenClienteDto(
        @NotNull Long proveedorId,
        String proveedorNombre,
        @NotNull @DecimalMin("0.0") @DecimalMax("1000.0") BigDecimal margenPorcentaje) {
}
