package com.distribuidora.configuracion.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ConfiguracionDto(@NotNull @DecimalMin("0.0") @DecimalMax("1000.0") BigDecimal margenGeneral) {
}
