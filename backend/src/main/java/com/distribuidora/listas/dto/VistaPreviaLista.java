package com.distribuidora.listas.dto;

import com.distribuidora.listas.LectorListaExcel.ErrorFila;

import java.util.List;

public record VistaPreviaLista(
        Long proveedorId,
        String proveedorNombre,
        List<String> hojasLeidas,
        int totalFilas,
        int sinStockProveedor,
        List<FilaPrevia> nuevos,
        List<FilaPrevia> cambiosPrecio,
        List<FilaPrevia> cambiosNombre,
        List<FilaPrevia> cambiosBulto,
        int sinCambios,
        List<ProductoAusente> noVienen,
        List<ErrorFila> errores,
        Long reemplazaListaId
) {
}
