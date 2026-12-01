package com.distribuidora.catalogo.dto;

import com.distribuidora.catalogo.Categoria;

import java.math.BigDecimal;

public record CategoriaResponse(Long id, String nombre, BigDecimal margenPorcentaje, boolean activo) {

    public static CategoriaResponse from(Categoria c) {
        return new CategoriaResponse(c.getId(), c.getNombre(), c.getMargenPorcentaje(), c.isActivo());
    }
}
