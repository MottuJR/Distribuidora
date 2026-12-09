package com.distribuidora.notascredito.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnularNotaRequest(@NotBlank(message = "Contá por qué se anula") @Size(max = 300) String motivo) {
}
