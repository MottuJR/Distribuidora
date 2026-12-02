package com.distribuidora.clientes.dto;

import com.distribuidora.clientes.Cliente;

public record ClienteResponse(Long id, String nombre, String telefono, String direccion, String localidad, String cuit,
                              String email, String notas, boolean activo) {

    public static ClienteResponse from(Cliente c) {
        return new ClienteResponse(c.getId(), c.getNombre(), c.getTelefono(), c.getDireccion(), c.getLocalidad(),
                c.getCuit(), c.getEmail(), c.getNotas(), c.isActivo());
    }
}
