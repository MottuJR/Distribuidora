package com.distribuidora.cobros.dto;

import com.distribuidora.cobros.MedioCobro;
import com.distribuidora.cobros.TipoMedio;

import java.math.BigDecimal;

public record MedioResponse(Long id, TipoMedio tipo, BigDecimal monto, Long cuentaDestinoId, String cuentaDestinoNombre,
                            Long comprobanteId, boolean anulado, String motivoAnulacion, String anuladoPorNombre) {

    public static MedioResponse from(MedioCobro m) {
        return new MedioResponse(m.getId(), m.getTipo(), m.getMonto(),
                m.getCuentaDestino() != null ? m.getCuentaDestino().getId() : null,
                m.getCuentaDestino() != null ? m.getCuentaDestino().getNombre() : null,
                m.getComprobanteId(), m.isAnulado(), m.getMotivoAnulacion(),
                m.getAnuladoPor() != null ? m.getAnuladoPor().getNombre() : null);
    }
}
