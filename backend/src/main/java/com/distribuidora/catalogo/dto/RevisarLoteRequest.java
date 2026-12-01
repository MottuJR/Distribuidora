package com.distribuidora.catalogo.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Marca varios productos como revisados de una; si viene categoriaId, también se la asigna. */
public record RevisarLoteRequest(@NotEmpty List<Long> productoIds, Long categoriaId) {
}
