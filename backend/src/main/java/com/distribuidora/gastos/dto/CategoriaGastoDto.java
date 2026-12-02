package com.distribuidora.gastos.dto;

import com.distribuidora.gastos.CategoriaGasto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoriaGastoDto(Long id, @NotBlank @Size(max = 100) String nombre, Boolean activa) {

    public static CategoriaGastoDto from(CategoriaGasto c) {
        return new CategoriaGastoDto(c.getId(), c.getNombre(), c.isActiva());
    }
}
