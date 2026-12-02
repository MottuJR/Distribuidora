package com.distribuidora.cobros.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnularCobroRequest(@NotBlank(message = "Indicá el motivo") @Size(max = 300) String motivo) {
}
