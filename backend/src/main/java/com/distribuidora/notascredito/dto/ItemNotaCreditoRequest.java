package com.distribuidora.notascredito.dto;

import com.distribuidora.notascredito.DestinoDevolucion;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Unidades de una línea del pedido que se devuelven y a dónde van. */
public record ItemNotaCreditoRequest(@NotBlank String clave, @Min(1) int unidades,
                                     @NotNull(message = "Elegí si vuelve al depósito o se pierde") DestinoDevolucion destino) {
}
