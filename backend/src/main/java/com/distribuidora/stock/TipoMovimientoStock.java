package com.distribuidora.stock;

/** COMPRA: sobrante de una compra. PEDIDO: se vendió (o se devolvió al editar/cancelar). AJUSTE: a mano. CONSUMO: lo sacó un empleado (o lo devolvió al anularse). DEVOLUCION: lo devolvió un cliente (nota de crédito). */
public enum TipoMovimientoStock {
    COMPRA, PEDIDO, AJUSTE, CONSUMO, DEVOLUCION
}
