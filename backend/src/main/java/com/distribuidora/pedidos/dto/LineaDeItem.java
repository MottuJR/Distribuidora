package com.distribuidora.pedidos.dto;

/** Cuánto de un ítem de lista hay en un pedido (no cancelado). */
public record LineaDeItem(Long itemListaId, Long pedidoId, String clienteNombre, int cantidadTotal) {
}
