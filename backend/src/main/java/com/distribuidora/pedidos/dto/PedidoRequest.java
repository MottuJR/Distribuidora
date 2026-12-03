package com.distribuidora.pedidos.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record PedidoRequest(
        @NotNull Long clienteId,
        @Size(max = 500) String observaciones,
        @NotEmpty(message = "El pedido no tiene productos") List<@Valid ItemPedidoRequest> items,
        // Solo el dueño, al editar: las líneas toman el precio de hoy (ver PedidoService.preciosActuales).
        Boolean recalcularPrecios
) {
}
