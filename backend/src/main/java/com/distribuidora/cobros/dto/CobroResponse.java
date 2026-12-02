package com.distribuidora.cobros.dto;

import com.distribuidora.cobros.Cobro;
import com.distribuidora.cobros.MedioCobro;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

public record CobroResponse(
        Long id,
        Long clienteId,
        String clienteNombre,
        Long pedidoId,
        Long usuarioId,
        String usuarioNombre,
        Instant fecha,
        BigDecimal total,
        String observaciones,
        boolean anulado,
        String motivoAnulacion,
        Instant fechaAnulacion,
        String anuladoPorNombre,
        List<MedioResponse> medios
) {

    public static CobroResponse from(Cobro c) {
        return new CobroResponse(c.getId(), c.getCliente().getId(), c.getCliente().getNombre(),
                c.getPedido() != null ? c.getPedido().getId() : null, c.getUsuario().getId(), c.getUsuario().getNombre(),
                c.getFecha(), c.getTotal(), c.getObservaciones(), c.isAnulado(), c.getMotivoAnulacion(),
                c.getFechaAnulacion(), c.getAnuladoPor() != null ? c.getAnuladoPor().getNombre() : null,
                c.getMedios().stream().sorted(Comparator.comparing(MedioCobro::getTipo)).map(MedioResponse::from).toList());
    }
}
