package com.distribuidora.pedidos.dto;

import com.distribuidora.pedidos.ItemPedido;

import java.math.BigDecimal;

public record ItemPedidoResponse(
        Long id,
        Long itemListaId,
        Long productoId,
        /** true = sale del depósito propio (itemListaId en null). */
        boolean desdeStock,
        String codigoBarras,
        String proveedorNombre,
        String descripcion,
        String presentacion,
        int unidadesPorBulto,
        int bultos,
        int unidades,
        int cantidadTotal,
        BigDecimal precioUnitario,
        BigDecimal subtotal,
        /** El que calculó el sistema; precioManual (o null) y el descuento los pone el dueño solo para este pedido. */
        BigDecimal precioLista,
        BigDecimal precioManual,
        BigDecimal descuentoPorcentaje
) {

    public static ItemPedidoResponse from(ItemPedido i) {
        return new ItemPedidoResponse(i.getId(), i.getItemLista() != null ? i.getItemLista().getId() : null,
                i.getProducto().getId(), i.isDesdeStock(),
                i.getProducto().getCodigoBarras(), i.getProducto().getProveedor().getNombre(), i.getDescripcion(),
                i.getPresentacion(), i.getUnidadesPorBulto(), i.getBultos(), i.getUnidades(), i.getCantidadTotal(),
                i.getPrecioUnitario(), i.getSubtotal(), i.getPrecioLista(), i.getPrecioManual(), i.getDescuentoPorcentaje());
    }
}
