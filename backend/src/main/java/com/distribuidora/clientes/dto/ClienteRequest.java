package com.distribuidora.clientes.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Solo el nombre es obligatorio. */
public record ClienteRequest(
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 40) String telefono,
        @Size(max = 200) String direccion,
        @Size(max = 100) String localidad,
        @Size(max = 20) String cuit,
        @Email @Size(max = 160) String email,
        @Size(max = 500) String notas,
        Boolean activo
) {
}
