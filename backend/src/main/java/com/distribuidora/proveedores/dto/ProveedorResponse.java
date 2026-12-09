package com.distribuidora.proveedores.dto;

import com.distribuidora.proveedores.Proveedor;

public record ProveedorResponse(Long id, String nombre, String contacto, String telefono, String email, boolean activo,
                                boolean vendeSuelto, java.math.BigDecimal margenPorcentaje) {

    public static ProveedorResponse from(Proveedor p) {
        return new ProveedorResponse(p.getId(), p.getNombre(), p.getContacto(), p.getTelefono(), p.getEmail(), p.isActivo(), p.isVendeSuelto(),
                p.getMargenPorcentaje());
    }
}
