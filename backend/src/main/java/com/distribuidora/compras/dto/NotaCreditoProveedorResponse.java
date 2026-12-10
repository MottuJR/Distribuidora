package com.distribuidora.compras.dto;

import com.distribuidora.compras.NotaCreditoProveedor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Nota de crédito de un proveedor: de qué compra salió y, si ya se aplicó, en qué compra. */
public record NotaCreditoProveedorResponse(Long id, Long proveedorId, String proveedorNombre, Long compraId, Instant fecha,
                                           BigDecimal total, Long compraAplicadaId, Instant aplicadaEl, List<Item> items) {

    public record Item(Long productoId, String descripcion, String presentacion, int unidades, BigDecimal precioUnitario,
                       BigDecimal subtotal) {
    }

    public static NotaCreditoProveedorResponse from(NotaCreditoProveedor n) {
        return new NotaCreditoProveedorResponse(n.getId(), n.getProveedor().getId(), n.getProveedor().getNombre(),
                n.getCompra().getId(), n.getFecha(), n.getTotal(),
                n.getCompraAplicada() != null ? n.getCompraAplicada().getId() : null, n.getAplicadaEl(),
                n.getItems().stream().map(i -> new Item(i.getProducto().getId(), i.getDescripcion(), i.getPresentacion(),
                        i.getUnidades(), i.getPrecioUnitario(), i.getSubtotal())).toList());
    }
}
