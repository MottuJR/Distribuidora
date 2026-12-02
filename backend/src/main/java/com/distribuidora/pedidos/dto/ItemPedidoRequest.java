package com.distribuidora.pedidos.dto;

import jakarta.validation.constraints.Min;

/**
 * Cantidad en bultos y/o unidades sueltas (la unidad no se parte). Cada línea es de la lista de la
 * semana (itemListaId) o del depósito propio (productoStockId), nunca de las dos.
 */
public record ItemPedidoRequest(Long itemListaId, Long productoStockId, @Min(0) int bultos, @Min(0) int unidades) {

    public String clave() {
        return productoStockId != null ? "S" + productoStockId : "L" + itemListaId;
    }
}
