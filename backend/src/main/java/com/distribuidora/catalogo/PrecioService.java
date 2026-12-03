package com.distribuidora.catalogo;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Precio de venta = costo por unidad × (1 + margen %), redondeado a centavos.
 * El margen sale, en este orden, del margen especial del cliente para ese proveedor, del producto, de su
 * categoría o del margen general.
 */
@Service
public class PrecioService {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    public PrecioVenta calcular(Producto producto, BigDecimal costoUnitario, int unidadesPorBulto, BigDecimal margenGeneral) {
        return calcular(producto, costoUnitario, unidadesPorBulto, margenGeneral, java.util.Map.of());
    }

    /** margenesCliente: proveedorId → margen especial del cliente (vacío si no tiene). */
    public PrecioVenta calcular(Producto producto, BigDecimal costoUnitario, int unidadesPorBulto, BigDecimal margenGeneral,
                                java.util.Map<Long, BigDecimal> margenesCliente) {
        BigDecimal margen;
        OrigenMargen origen;
        Long proveedorId = producto.getProveedor() != null ? producto.getProveedor().getId() : null;
        BigDecimal delCliente = proveedorId != null ? margenesCliente.get(proveedorId) : null;
        if (delCliente != null) {
            margen = delCliente;
            origen = OrigenMargen.CLIENTE;
        } else if (producto.getMargenPorcentaje() != null) {
            margen = producto.getMargenPorcentaje();
            origen = OrigenMargen.PRODUCTO;
        } else if (producto.getCategoria() != null && producto.getCategoria().getMargenPorcentaje() != null) {
            margen = producto.getCategoria().getMargenPorcentaje();
            origen = OrigenMargen.CATEGORIA;
        } else {
            margen = margenGeneral;
            origen = OrigenMargen.GENERAL;
        }
        BigDecimal unitario = costoUnitario
                .multiply(BigDecimal.ONE.add(margen.divide(CIEN, 6, RoundingMode.HALF_UP)))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal bulto = unitario.multiply(BigDecimal.valueOf(unidadesPorBulto));
        return new PrecioVenta(margen, origen, unitario, bulto);
    }
}
