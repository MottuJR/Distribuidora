package com.distribuidora.catalogo;

import java.math.BigDecimal;

/**
 * Precio de venta de un producto. El precio del bulto es el de la unidad (ya redondeado a
 * centavos) por las unidades del bulto, así vender un bulto o sus unidades sueltas cuesta lo mismo.
 */
public record PrecioVenta(BigDecimal margenPorcentaje, OrigenMargen origenMargen, BigDecimal precioUnitario,
                          BigDecimal precioBulto) {
}
