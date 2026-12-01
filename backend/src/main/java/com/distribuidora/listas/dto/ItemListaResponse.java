package com.distribuidora.listas.dto;

import com.distribuidora.catalogo.EstadoRevision;

import java.math.BigDecimal;

/**
 * Un producto ofrecido en una lista. mejorCostoUnitario/proveedoresConMismoCodigo comparan contra
 * las otras listas vigentes que traen el mismo código de barras.
 */
public record ItemListaResponse(
        Long itemId,
        Long listaId,
        Long productoId,
        Long proveedorId,
        String proveedorNombre,
        String codigoBarras,
        String nombre,
        String presentacion,
        int unidadesPorBulto,
        BigDecimal costoUnitario,
        BigDecimal costoBulto,
        String rubro,
        boolean stockProveedor,
        Long categoriaId,
        String categoriaNombre,
        EstadoRevision estadoRevision,
        BigDecimal mejorCostoUnitario,
        int proveedoresConMismoCodigo
) {
}
