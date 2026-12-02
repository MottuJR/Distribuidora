package com.distribuidora.pedidos.dto;

import com.distribuidora.pedidos.FaltantePedido;

import java.math.BigDecimal;

/** Lo que no vino del mayorista y se le sacó al pedido. */
public record FaltanteResponse(Long id, Long pedidoId, String clienteNombre, Long itemListaId, String descripcion,
                               String presentacion, int unidades, BigDecimal precioUnitario, BigDecimal subtotal) {

    public static FaltanteResponse from(FaltantePedido f) {
        return new FaltanteResponse(f.getId(), f.getPedido().getId(), f.getPedido().getCliente().getNombre(),
                f.getItemLista().getId(), f.getDescripcion(), f.getPresentacion(), f.getUnidades(), f.getPrecioUnitario(),
                f.getPrecioUnitario().multiply(BigDecimal.valueOf(f.getUnidades())));
    }
}
