package com.distribuidora.pedidos.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;

/**
 * Cantidad en bultos y/o unidades sueltas (la unidad no se parte). Cada línea es de la lista de la
 * semana (itemListaId) o del depósito propio (productoStockId), nunca de las dos.
 * Solo si lo manda el dueño: precioUnitario propio para este pedido (null = el de lista) y descuentoPorcentaje
 * (null o 0 = sin descuento). De cualquier otro usuario se ignoran y la línea conserva lo que tenía.
 */
public record ItemPedidoRequest(Long itemListaId, Long productoStockId, @Min(0) int bultos, @Min(0) int unidades,
                                @DecimalMin(value = "0.01", message = "El precio tiene que ser mayor a 0") BigDecimal precioUnitario,
                                @DecimalMin(value = "0", message = "El descuento no puede ser negativo")
                                @DecimalMax(value = "99.99", message = "El descuento tiene que ser menor a 100%") BigDecimal descuentoPorcentaje) {

    public ItemPedidoRequest(Long itemListaId, Long productoStockId, int bultos, int unidades) {
        this(itemListaId, productoStockId, bultos, unidades, null, null);
    }

    public String clave() {
        return productoStockId != null ? "S" + productoStockId : "L" + itemListaId;
    }
}
