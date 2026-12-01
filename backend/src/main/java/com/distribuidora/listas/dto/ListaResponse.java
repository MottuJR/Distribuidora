package com.distribuidora.listas.dto;

import com.distribuidora.listas.EstadoLista;
import com.distribuidora.listas.ListaProveedor;

import java.time.Instant;

public record ListaResponse(
        Long id,
        Long proveedorId,
        String proveedorNombre,
        String nombreArchivo,
        EstadoLista estado,
        Instant fechaCarga,
        Instant fechaRetiro,
        String usuarioNombre,
        long cantidadItems
) {

    public static ListaResponse from(ListaProveedor l, long cantidadItems) {
        return new ListaResponse(l.getId(), l.getProveedor().getId(), l.getProveedor().getNombre(), l.getNombreArchivo(),
                l.getEstado(), l.getFechaCarga(), l.getFechaRetiro(),
                l.getUsuario() != null ? l.getUsuario().getNombre() : null, cantidadItems);
    }
}
