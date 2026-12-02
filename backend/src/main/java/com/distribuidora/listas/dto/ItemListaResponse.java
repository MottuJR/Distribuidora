package com.distribuidora.listas.dto;

import com.distribuidora.catalogo.EstadoRevision;
import com.distribuidora.catalogo.OrigenMargen;

import java.math.BigDecimal;

/**
 * Un producto ofrecido en una lista, con su precio de venta.
 *
 * <p>Los campos de costo (costoUnitario, costoBulto, mejorCostoUnitario, margen) vienen en null
 * para el vendedor: solo ve el precio de venta.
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
        BigDecimal precioUnitario,
        BigDecimal precioBulto,
        BigDecimal costoUnitario,
        BigDecimal costoBulto,
        BigDecimal margenPorcentaje,
        OrigenMargen origenMargen,
        String rubro,
        Long categoriaId,
        String categoriaNombre,
        EstadoRevision estadoRevision,
        BigDecimal mejorCostoUnitario,
        int proveedoresConMismoCodigo,
        boolean pedidosCerrados,
        /** Listas en PDF: el precio como vino (por unidad o por caja); null para el vendedor y en listas Excel. */
        BigDecimal precioLista,
        Boolean precioPorBulto,
        /** Falta confirmar bulto y precio: no se vende todavía. */
        boolean aConfirmar
) {
}
