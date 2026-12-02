package com.distribuidora.empleados.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record MargenRequest(@NotNull @DecimalMin("0") @DecimalMax("1000") BigDecimal margen) {
}
