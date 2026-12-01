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
        boolean revisado
) {
}
