package com.distribuidora.gastos.dto;

import com.distribuidora.gastos.CategoriaGasto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** esSueldo: los gastos de esta categoría piden el empleado al que se le pagó. */
public record CategoriaGastoDto(Long id, @NotBlank @Size(max = 100) String nombre, Boolean activa, Boolean esSueldo) {

    public static CategoriaGastoDto from(CategoriaGasto c) {
        return new CategoriaGastoDto(c.getId(), c.getNombre(), c.isActiva(), c.isEsSueldo());
    }
}
