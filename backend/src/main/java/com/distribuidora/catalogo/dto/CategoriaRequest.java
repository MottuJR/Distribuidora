package com.distribuidora.catalogo.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CategoriaRequest(
        @NotBlank @Size(max = 100) String nombre,
        @DecimalMin("0.0") BigDecimal margenPorcentaje,
        Boolean activo
) {
}
