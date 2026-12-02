package com.distribuidora.proveedores.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProveedorRequest(
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 150) String contacto,
        @Size(max = 30) String telefono,
        @Email @Size(max = 160) String email,
        Boolean activo,
        /** Vende por unidad, no solo bulto cerrado (null = no cambia). */
        Boolean vendeSuelto
) {
}
