package com.distribuidora.compras.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Sacarle a un pedido unidades de un producto que no vino. */
public record FaltanteRequest(@NotNull Long pedidoId, @NotNull Long itemListaId, @Min(1) int unidades) {
}
