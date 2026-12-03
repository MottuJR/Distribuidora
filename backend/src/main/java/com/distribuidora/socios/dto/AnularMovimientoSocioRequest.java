package com.distribuidora.socios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnularMovimientoSocioRequest(@NotBlank @Size(max = 300) String motivo) {
}
