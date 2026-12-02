package com.distribuidora.listas.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Cuántas unidades trae la caja y si el precio de la lista es por caja, por producto. */
public record FormatoRequest(@NotEmpty List<@Valid Item> items) {

    public record Item(@NotNull Long itemId, @Min(1) @Max(1000) int unidadesPorBulto, boolean precioPorBulto) {
    }
}
