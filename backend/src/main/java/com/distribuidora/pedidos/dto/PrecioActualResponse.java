package com.distribuidora.pedidos.dto;

import java.math.BigDecimal;

/** El precio que tendría hoy una línea del pedido (clave "L" + itemListaId o "S" + productoId). */
public record PrecioActualResponse(String clave, BigDecimal precioUnitario) {
}
