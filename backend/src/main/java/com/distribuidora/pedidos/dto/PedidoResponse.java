package com.distribuidora.pedidos.dto;

import com.distribuidora.pedidos.EstadoPedido;
import com.distribuidora.pedidos.Pedido;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** items viene vacío en los listados (solo se manda en el detalle); cantidadItems siempre. */
public record PedidoResponse(
        Long id,
        Long clienteId,
        String clienteNombre,
        Long vendedorId,
        String vendedorNombre,
        EstadoPedido estado,
        Instant fecha,
        Instant fechaEntrega,
        String observaciones,
        BigDecimal total,
        /** Lo que costó al proveedor (sin margen). Solo en los listados y nunca para el vendedor. */
        BigDecimal costoTotal,
        long cantidadItems,
        List<ItemPedidoResponse> items,
        /** Lo que no vino del mayorista y se le sacó (solo en el detalle). */
        List<FaltanteResponse> faltantes,
        /** Lo que se rompió en el reparto y se le sacó (solo en el detalle). */
        List<RoturaResponse> roturas
) {

    public static PedidoResponse resumen(Pedido p, long cantidadItems, BigDecimal costoTotal) {
        return new PedidoResponse(p.getId(), p.getCliente().getId(), p.getCliente().getNombre(), p.getVendedor().getId(),
                p.getVendedor().getNombre(), p.getEstado(), p.getFecha(), p.getFechaEntrega(), p.getObservaciones(),
                p.getTotal(), costoTotal, cantidadItems, List.of(), List.of(), List.of());
    }

    public static PedidoResponse detalle(Pedido p) {
        return detalle(p, List.of(), List.of());
    }

    public static PedidoResponse detalle(Pedido p, List<FaltanteResponse> faltantes, List<RoturaResponse> roturas) {
        return new PedidoResponse(p.getId(), p.getCliente().getId(), p.getCliente().getNombre(), p.getVendedor().getId(),
                p.getVendedor().getNombre(), p.getEstado(), p.getFecha(), p.getFechaEntrega(), p.getObservaciones(),
                p.getTotal(), null, p.getItems().size(), p.getItems().stream().map(ItemPedidoResponse::from).toList(), faltantes,
                roturas);
    }
}
