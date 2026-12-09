package com.distribuidora.clientes.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Un margen especial del cliente, de un proveedor o de una categoría (uno de los dos); en la respuesta vienen los nombres. */
public record MargenClienteDto(
        Long proveedorId,
        String proveedorNombre,
        Long categoriaId,
        String categoriaNombre,
        @NotNull @DecimalMin("0.0") @DecimalMax("1000.0") BigDecimal margenPorcentaje) {
}
