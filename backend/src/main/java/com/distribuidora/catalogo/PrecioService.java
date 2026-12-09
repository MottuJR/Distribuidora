package com.distribuidora.catalogo;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Precio de venta = costo por unidad × (1 + margen %), redondeado a centavos.
 * El margen sale, en este orden, del margen especial del cliente (para la categoría del producto o, si no, para su
 * proveedor), del producto, de su categoría, de su proveedor o del margen general.
 */
@Service
public class PrecioService {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    public PrecioVenta calcular(Producto producto, BigDecimal costoUnitario, int unidadesPorBulto, BigDecimal margenGeneral) {
        return calcular(producto, costoUnitario, unidadesPorBulto, margenGeneral, MargenesCliente.NINGUNO);
    }

    /** margenesCliente: los especiales del cliente al que se le vende (NINGUNO si no hay). */
    public PrecioVenta calcular(Producto producto, BigDecimal costoUnitario, int unidadesPorBulto, BigDecimal margenGeneral,
                                MargenesCliente margenesCliente) {
        BigDecimal margen;
        OrigenMargen origen;
        BigDecimal delCliente = margenesCliente.para(producto);
        if (delCliente != null) {
            margen = delCliente;
            origen = OrigenMargen.CLIENTE;
        } else if (producto.getMargenPorcentaje() != null) {
            margen = producto.getMargenPorcentaje();
            origen = OrigenMargen.PRODUCTO;
        } else if (producto.getCategoria() != null && producto.getCategoria().getMargenPorcentaje() != null) {
            margen = producto.getCategoria().getMargenPorcentaje();
            origen = OrigenMargen.CATEGORIA;
        } else if (producto.getProveedor() != null && producto.getProveedor().getMargenPorcentaje() != null) {
            margen = producto.getProveedor().getMargenPorcentaje();
            origen = OrigenMargen.PROVEEDOR;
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
