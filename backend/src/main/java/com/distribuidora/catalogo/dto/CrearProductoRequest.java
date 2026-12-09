package com.distribuidora.catalogo.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Alta a mano de un producto (no vino en una lista). Sin código de barras se le pone uno interno (MAN-000123). */
public record CrearProductoRequest(
        @NotNull(message = "Elegí el proveedor") Long proveedorId,
        @Size(max = 30) String codigoBarras,
        @NotBlank(message = "Poné el nombre") @Size(max = 200) String nombre,
        @Size(max = 60) String presentacion,
        @Min(value = 1, message = "El bulto trae al menos 1 unidad") int unidadesPorBulto,
        @NotNull(message = "Poné el costo por unidad") @DecimalMin(value = "0.01", message = "El costo tiene que ser mayor a 0") BigDecimal costoUnitario,
        Long categoriaId,
        @DecimalMin("0.0") BigDecimal margenPorcentaje
) {
}
