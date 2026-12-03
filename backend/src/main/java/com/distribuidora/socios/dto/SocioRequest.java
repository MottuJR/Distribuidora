package com.distribuidora.socios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SocioRequest(
        @NotBlank @Size(max = 100) String nombre,
        @Size(max = 50) String telefono,
        @Size(max = 500) String notas,
        boolean esDueno,
        Boolean activo
) {
}
