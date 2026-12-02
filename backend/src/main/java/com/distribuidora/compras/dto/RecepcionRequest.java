package com.distribuidora.compras.dto;

import com.distribuidora.compras.DestinoExtra;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/** Correcciones a mano de la recepción: lo que llegó, su precio y qué hacer con lo que vino de más. */
public record RecepcionRequest(@NotEmpty List<@Valid Item> items) {

    public record Item(@NotNull Long itemListaId, @NotNull @Min(0) Integer unidadesRecibidas,
                       @DecimalMin("0") BigDecimal costoUnitario, DestinoExtra destinoExtra) {
    }
}
