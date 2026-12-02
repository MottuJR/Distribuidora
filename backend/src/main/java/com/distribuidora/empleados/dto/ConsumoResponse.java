package com.distribuidora.empleados.dto;

import com.distribuidora.empleados.ConsumoEmpleado;
import com.distribuidora.empleados.EstadoConsumo;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ConsumoResponse(Long id, LocalDate fecha, Long empleadoId, Long productoId, String productoNombre,
                              int cantidad, BigDecimal costoUnitario, BigDecimal margen, BigDecimal total,
                              EstadoConsumo estado, Long gastoId, LocalDate resueltoEl, String motivo,
                              String registradoPor, String resueltoPor) {

    public static ConsumoResponse from(ConsumoEmpleado c) {
        return new ConsumoResponse(c.getId(), c.getFecha(), c.getEmpleado().getId(), c.getProducto().getId(),
                c.getProducto().getNombre(), c.getCantidad(), c.getCostoUnitario(), c.getMargen(), c.getTotal(),
                c.getEstado(), c.getGastoId(), c.getResueltoEl(), c.getMotivo(), c.getUsuario().getNombre(),
                c.getResueltoPor() != null ? c.getResueltoPor().getNombre() : null);
    }
}
