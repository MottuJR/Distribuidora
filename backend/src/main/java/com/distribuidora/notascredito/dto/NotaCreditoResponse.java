package com.distribuidora.notascredito.dto;

import com.distribuidora.notascredito.DestinoDevolucion;
import com.distribuidora.notascredito.MotivoNotaCredito;
import com.distribuidora.notascredito.NotaCredito;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record NotaCreditoResponse(Long id, Long clienteId, String clienteNombre, String clienteDireccion, String clienteCuit,
                                  Long pedidoId, Instant fecha, MotivoNotaCredito motivo, String motivoEtiqueta,
                                  String detalle, BigDecimal montoLibre, BigDecimal total, String usuarioNombre,
                                  boolean anulada, String motivoAnulacion, List<Item> items) {

    public record Item(String clave, String descripcion, String presentacion, int unidades, BigDecimal precioUnitario,
                       BigDecimal subtotal, DestinoDevolucion destino) {
    }

    public static NotaCreditoResponse from(NotaCredito n) {
        return new NotaCreditoResponse(n.getId(), n.getCliente().getId(), n.getCliente().getNombre(),
                n.getCliente().getDireccion(), n.getCliente().getCuit(), n.getPedidoId(), n.getFecha(), n.getMotivo(),
                n.getMotivo().etiqueta(), n.getDetalle(), n.getMontoLibre(), n.getTotal(), n.getUsuario().getNombre(),
                n.isAnulada(), n.getMotivoAnulacion(),
                n.getItems().stream().map(i -> new Item(i.getClave(), i.getDescripcion(), i.getPresentacion(), i.getUnidades(),
                        i.getPrecioUnitario(), i.getSubtotal(), i.getDestino())).toList());
    }
}
