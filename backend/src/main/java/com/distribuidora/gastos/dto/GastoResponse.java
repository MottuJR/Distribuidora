package com.distribuidora.gastos.dto;

import com.distribuidora.gastos.Gasto;
import com.distribuidora.gastos.MedioGasto;
import com.distribuidora.gastos.TipoPago;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GastoResponse(Long id, LocalDate fecha, Long categoriaId, String categoriaNombre, String descripcion,
                            BigDecimal monto, MedioGasto medio, Long cuentaId, String cuentaNombre, String usuarioNombre,
                            boolean anulado, String motivoAnulacion, Long empleadoId, String empleadoNombre,
                            TipoPago tipoPago, BigDecimal descuentoConsumos, BigDecimal enMano, Long comprobanteId) {

    public static GastoResponse from(Gasto g) {
        return new GastoResponse(g.getId(), g.getFecha(), g.getCategoria().getId(), g.getCategoria().getNombre(),
                g.getDescripcion(), g.getMonto(), g.getMedio(), g.getCuenta() != null ? g.getCuenta().getId() : null,
                g.getCuenta() != null ? g.getCuenta().getNombre() : null, g.getUsuario().getNombre(), g.isAnulado(),
                g.getMotivoAnulacion(), g.getEmpleado() != null ? g.getEmpleado().getId() : null,
                g.getEmpleado() != null ? g.getEmpleado().getNombre() : null, g.getTipoPago(), g.getDescuentoConsumos(),
                g.getEnMano(), g.getComprobanteId());
    }
}
