package com.distribuidora.pedidos.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Cantidad en bultos y/o unidades sueltas (la unidad no se parte). */
public record ItemPedidoRequest(@NotNull Long itemListaId, @Min(0) int bultos, @Min(0) int unidades) {
}
