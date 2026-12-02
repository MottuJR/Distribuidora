package com.distribuidora.compras.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record BultosRequest(@NotEmpty List<@Valid Item> items) {

    public record Item(@NotNull Long itemListaId, @Min(0) int bultos) {
    }
}
