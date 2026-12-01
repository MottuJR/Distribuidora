package com.distribuidora.auth.dto;

import com.distribuidora.core.usuario.Rol;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// password es opcional: si viene null o en blanco, se deja la contraseña actual sin tocar.
public record ActualizarUsuarioRequest(
        @NotBlank String nombre,
        @NotBlank @Email String email,
        @NotNull Rol rol,
        boolean activo,
        @Size(min = 8) String password
) {
}
