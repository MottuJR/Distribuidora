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
        long cantidadItems,
        /** Listas en PDF: productos a los que falta confirmar bulto y precio. */
        long aConfirmar
) {

    public static ListaResponse from(ListaProveedor l, long cantidadItems) {
        return from(l, cantidadItems, 0);
    }

    public static ListaResponse from(ListaProveedor l, long cantidadItems, long aConfirmar) {
        return new ListaResponse(l.getId(), l.getProveedor().getId(), l.getProveedor().getNombre(), l.getNombreArchivo(),
                l.getEstado(), l.getFechaCarga(), l.getFechaRetiro(),
                l.getUsuario() != null ? l.getUsuario().getNombre() : null, cantidadItems, aConfirmar);
    }
}
