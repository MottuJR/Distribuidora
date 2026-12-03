package com.distribuidora.stock.dto;

import com.distribuidora.stock.TipoAjusteStock;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * cantidad positiva = entra al depósito; negativa = sale. tipo dice qué fue (pérdida, faltante, sobrante, stock
 * inicial o error de carga) y si cuenta en la plata.
 */
public record AjusteStockRequest(int cantidad, @NotNull(message = "Elegí qué fue el ajuste") TipoAjusteStock tipo,
                                 @NotBlank @Size(max = 300) String motivo) {
}
