package com.distribuidora.pedidos.dto;

import com.distribuidora.pedidos.EstadoPedido;

import java.time.Instant;

/** Cuánto de un ítem de lista hay en un pedido (no cancelado). */
public record LineaDeItem(Long itemListaId, Long pedidoId, String clienteNombre, int cantidadTotal, EstadoPedido estado,
                          Instant fecha) {
}
