package com.distribuidora.compras.dto;

import jakarta.validation.constraints.NotNull;

public record NuevaCompraDepositoRequest(@NotNull(message = "Elegí el proveedor") Long proveedorId) {
}
