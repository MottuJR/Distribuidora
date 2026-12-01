package com.distribuidora.catalogo.dto;

import com.distribuidora.catalogo.EstadoRevision;
import com.distribuidora.catalogo.Producto;

import java.math.BigDecimal;

public record ProductoResponse(
        Long id,
        Long proveedorId,
        String proveedorNombre,
        String codigoBarras,
        String nombre,
        String nombreProveedor,
        String presentacion,
        int unidadesPorBulto,
        BigDecimal costoUnitario,
        String rubro,
        boolean stockProveedor,
        Long categoriaId,
        String categoriaNombre,
        BigDecimal margenPorcentaje,
        EstadoRevision estadoRevision,
        boolean activo
) {

    public static ProductoResponse from(Producto p) {
        return new ProductoResponse(
                p.getId(),
                p.getProveedor().getId(),
                p.getProveedor().getNombre(),
                p.getCodigoBarras(),
                p.getNombre(),
                p.getNombreProveedor(),
                p.getPresentacion(),
                p.getUnidadesPorBulto(),
                p.getCostoUnitario(),
                p.getRubro(),
                p.isStockProveedor(),
                p.getCategoria() != null ? p.getCategoria().getId() : null,
                p.getCategoria() != null ? p.getCategoria().getNombre() : null,
                p.getMargenPorcentaje(),
                p.getEstadoRevision(),
                p.isActivo());
    }
}
