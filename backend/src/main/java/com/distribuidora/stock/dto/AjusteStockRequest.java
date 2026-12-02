package com.distribuidora.stock.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** cantidad positiva = entra al depósito (conteo, devolución); negativa = sale (rotura, consumo, faltante). */
public record AjusteStockRequest(int cantidad, @NotBlank @Size(max = 300) String motivo) {
}
