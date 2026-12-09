package com.distribuidora.catalogo;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Márgenes especiales del cliente al que se le vende: por categoría (ej. Sodas 3%) y por proveedor (ej. Mariano Max 2%).
 * Si el producto cae en las dos, gana la categoría por ser más puntual.
 */
public record MargenesCliente(Map<Long, BigDecimal> porProveedor, Map<Long, BigDecimal> porCategoria) {

    public static final MargenesCliente NINGUNO = new MargenesCliente(Map.of(), Map.of());

    /** El margen especial que le toca a ese producto, o null si el cliente no tiene uno que lo alcance. */
    public BigDecimal para(Producto producto) {
        if (producto.getCategoria() != null && producto.getCategoria().getId() != null) {
            BigDecimal deCategoria = porCategoria.get(producto.getCategoria().getId());
            if (deCategoria != null) return deCategoria;
        }
        if (producto.getProveedor() != null && producto.getProveedor().getId() != null) {
            return porProveedor.get(producto.getProveedor().getId());
        }
        return null;
    }
}
