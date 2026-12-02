package com.distribuidora.cobros.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CobroRequest(
        @NotNull Long clienteId,
        Long pedidoId,
        @Size(max = 500) String observaciones,
        @NotEmpty(message = "Indicá cómo pagó") List<@Valid MedioRequest> medios
) {
}
