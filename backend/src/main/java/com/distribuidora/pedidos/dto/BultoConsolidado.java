package com.distribuidora.pedidos.dto;

import java.util.List;

/**
 * Lo pedido de un producto entre todos los pedidos de la semana, pasado a bultos.
 * Ej.: bulto de 12 y 13 u. pedidas → 1 bulto completo, 1 u. suelta, faltan 11 para cerrar el bulto.
 * En {@code quienes}, cada pedido con lo que pidió (al vendedor, solo los suyos).
 */
public record BultoConsolidado(
        Long itemListaId,
        Long productoId,
        String nombre,
        String presentacion,
        String proveedorNombre,
        int unidadesPorBulto,
        long unidadesPedidas,
        long bultosCompletos,
        long unidadesSueltas,
        long faltanParaCerrar,
        long cantidadPedidos,
        boolean pedidosCerrados,
        List<QuienPidio> quienes
) {
    public record QuienPidio(Long pedidoId, String clienteNombre, int bultos, int unidades, int cantidadTotal) {
    }
}
