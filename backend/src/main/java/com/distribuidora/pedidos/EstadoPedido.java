package com.distribuidora.pedidos;

public enum EstadoPedido {
    /** Tomado; se puede editar (por ejemplo, si el proveedor no entregó algo). */
    PENDIENTE,
    ENTREGADO,
    CANCELADO
}
