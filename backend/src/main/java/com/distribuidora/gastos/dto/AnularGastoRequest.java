package com.distribuidora.gastos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnularGastoRequest(@NotBlank @Size(max = 300) String motivo) {
}
