package com.distribuidora.empleados.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** Un producto del depósito que saca un empleado. Sin fecha = hoy. */
public record ConsumoRequest(@NotNull Long productoId, @Min(1) int cantidad, LocalDate fecha) {
}
