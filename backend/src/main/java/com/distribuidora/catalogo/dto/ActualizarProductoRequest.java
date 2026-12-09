package com.distribuidora.catalogo.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ActualizarProductoRequest(
        @NotBlank @Size(max = 200) String nombre,
        @Size(max = 60) String presentacion,
        @Min(1) int unidadesPorBulto,
        Long categoriaId,
        @DecimalMin("0.0") BigDecimal margenPorcentaje,
        boolean revisado,
        /** Solo productos de listas en PDF: el precio de la lista es por caja (true) o por unidad (false); null = no cambia. */
        Boolean precioPorBulto,
        /** Costo por unidad; null = no cambia. Cambia también el de la lista de esta semana y el del depósito. */
        @jakarta.validation.constraints.DecimalMin(value = "0.01", message = "El costo tiene que ser mayor a 0") BigDecimal costoUnitario
) {
}
