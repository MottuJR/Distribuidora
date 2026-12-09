package com.distribuidora.notascredito.dto;

import com.distribuidora.notascredito.MotivoNotaCredito;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Productos de un pedido entregado (pedidoId + items) y/o un monto libre. */
public record NotaCreditoRequest(
        @NotNull Long clienteId,
        Long pedidoId,
        @NotNull(message = "Elegí el motivo") MotivoNotaCredito motivo,
        @Size(max = 300) String detalle,
        @DecimalMin("0.00") BigDecimal montoLibre,
        List<@Valid ItemNotaCreditoRequest> items) {
}
