package com.distribuidora.pedidos.dto;

import com.distribuidora.pedidos.RoturaPedido;

import java.math.BigDecimal;
import java.time.Instant;

/** Lo que se rompió en el reparto y se le sacó al pedido. El costo no se manda al vendedor. */
public record RoturaResponse(Long id, String clave, String descripcion, String presentacion, int unidades,
                             BigDecimal precioUnitario, BigDecimal subtotal, BigDecimal costoTotal, String motivo,
                             String usuarioNombre, Instant fecha) {

    public static RoturaResponse from(RoturaPedido r, boolean incluirCosto) {
        return new RoturaResponse(r.getId(), r.clave(), r.getDescripcion(), r.getPresentacion(), r.getUnidades(),
                r.getPrecioUnitario(), r.getPrecioUnitario().multiply(BigDecimal.valueOf(r.getUnidades())),
                incluirCosto ? r.getCostoUnitario().multiply(BigDecimal.valueOf(r.getUnidades())).setScale(2, java.math.RoundingMode.HALF_UP) : null,
                r.getMotivo(), r.getUsuario() != null ? r.getUsuario().getNombre() : null, r.getFecha());
    }
}
