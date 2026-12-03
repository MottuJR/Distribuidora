package com.distribuidora.cobros.dto;

import com.distribuidora.cobros.CuentaDestino;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Se usa para pedir y para responder (id null al crear). */
public record CuentaDestinoDto(
        Long id,
        @NotBlank @Size(max = 100) String nombre,
        @Size(max = 150) String titular,
        @Size(max = 100) String aliasCbu,
        Boolean activa,
        /** De qué socio es; null = de la distribuidora. */
        Long socioId
) {

    public static CuentaDestinoDto from(CuentaDestino c) {
        return new CuentaDestinoDto(c.getId(), c.getNombre(), c.getTitular(), c.getAliasCbu(), c.isActiva(), c.getSocioId());
    }
}
