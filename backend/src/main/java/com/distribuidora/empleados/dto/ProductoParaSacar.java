package com.distribuidora.empleados.dto;

import java.math.BigDecimal;

/** Un producto del depósito que el empleado puede anotarse; precioUnitario es lo que le sale a él (costo + su margen). */
public record ProductoParaSacar(Long productoId, String codigoBarras, String nombre, String presentacion, int cantidad,
                                BigDecimal precioUnitario) {
}
