package com.distribuidora.compras;

public enum EstadoCompra {
    /** Pedidos cerrados, se están ajustando los bultos. Se puede reabrir la toma de pedidos. */
    BORRADOR,
    /** Se le pasó el pedido al proveedor; ya no se edita. */
    CONFIRMADA
}
