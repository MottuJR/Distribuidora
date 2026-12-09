package com.distribuidora.catalogo.dto;

import com.distribuidora.catalogo.EstadoRevision;
import com.distribuidora.catalogo.OrigenMargen;
import com.distribuidora.catalogo.PrecioVenta;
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
        Long categoriaId,
        String categoriaNombre,
        BigDecimal margenPorcentaje,
        BigDecimal margenEfectivo,
        OrigenMargen origenMargen,
        BigDecimal precioUnitario,
        BigDecimal precioBulto,
        EstadoRevision estadoRevision,
        boolean activo,
        /** Listas en PDF: el precio que manda el proveedor es por caja; null = no es de una lista en PDF. */
        Boolean precioPorBulto
) {

    public static ProductoResponse from(Producto p, PrecioVenta precio) {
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
                p.getCategoria() != null ? p.getCategoria().getId() : null,
                p.getCategoria() != null ? p.getCategoria().getNombre() : null,
                p.getMargenPorcentaje(),
                precio.margenPorcentaje(),
                precio.origenMargen(),
                precio.precioUnitario(),
                precio.precioBulto(),
                p.getEstadoRevision(),
                p.isActivo(),
                p.getPrecioPorBulto());
    }
}
