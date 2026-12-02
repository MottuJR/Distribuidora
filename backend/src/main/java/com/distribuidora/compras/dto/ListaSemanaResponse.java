package com.distribuidora.compras.dto;

import com.distribuidora.compras.EstadoCompra;

import java.time.Instant;

/** Estado de la semana para un proveedor: su lista vigente, si se cerró la toma de pedidos y su compra. */
public record ListaSemanaResponse(
        Long proveedorId,
        String proveedorNombre,
        Long listaId,
        Instant fechaCarga,
        boolean pedidosCerrados,
        Instant fechaCierre,
        long productosPedidos,
        long unidadesPedidas,
        Long compraId,
        EstadoCompra compraEstado
) {
}
