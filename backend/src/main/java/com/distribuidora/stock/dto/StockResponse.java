package com.distribuidora.stock.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Un producto del depósito. El precio de venta es el de la lista de la semana si el producto viene
 * en ella; si no, se calcula con el costo con que entró al stock. Costos en null para el vendedor.
 */
public record StockResponse(
        Long productoId,
        String codigoBarras,
        String nombre,
        String presentacion,
        String proveedorNombre,
        int unidadesPorBulto,
        int cantidad,
        BigDecimal costoUnitario,
        BigDecimal valorCosto,
        BigDecimal precioUnitario,
        BigDecimal precioBulto,
        boolean enListaDeLaSemana,
        Instant actualizado
) {
}
