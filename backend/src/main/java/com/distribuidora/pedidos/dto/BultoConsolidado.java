package com.distribuidora.pedidos.dto;

/**
 * Lo pedido de un producto entre todos los pedidos de la semana, pasado a bultos.
 * Ej.: bulto de 12 y 13 u. pedidas → 1 bulto completo, 1 u. suelta, faltan 11 para cerrar el bulto.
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
        boolean pedidosCerrados
) {
}
