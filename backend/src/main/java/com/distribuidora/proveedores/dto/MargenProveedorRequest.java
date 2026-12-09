package com.distribuidora.proveedores.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

/** Margen propio del proveedor; null = usa el general. */
public record MargenProveedorRequest(@DecimalMin("0.0") @DecimalMax("1000.0") BigDecimal margenPorcentaje) {
}
