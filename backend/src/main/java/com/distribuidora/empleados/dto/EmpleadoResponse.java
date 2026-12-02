package com.distribuidora.empleados.dto;

import com.distribuidora.core.usuario.Rol;

import java.math.BigDecimal;

/** Un empleado (usuario que no es cliente) con lo que debe de consumos. */
public record EmpleadoResponse(Long id, String nombre, Rol rol, boolean activo, BigDecimal margenConsumo,
                               long consumosPendientes, BigDecimal totalPendiente) {
}
