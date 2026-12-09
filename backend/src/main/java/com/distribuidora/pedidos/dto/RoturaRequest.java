package com.distribuidora.pedidos.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** clave: la de la línea del pedido ("L" + item de lista o "S" + producto del depósito). */
public record RoturaRequest(@NotBlank String clave, @Min(1) int unidades,
                            @NotBlank(message = "Contá qué pasó") @Size(max = 300) String motivo) {
}
