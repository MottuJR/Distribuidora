package com.distribuidora.compras.dto;

import com.distribuidora.compras.EstadoCompra;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CompraResponse(
        Long id,
        Long proveedorId,
        String proveedorNombre,
        Long listaId,
        EstadoCompra estado,
        Instant fecha,
        String usuarioNombre,
        Instant fechaConfirmada,
        boolean tieneExcelOriginal,
        long totalBultos,
        BigDecimal totalCosto,
        long unidadesSobrantes,
        long unidadesFaltantes,
        List<ItemCompraResponse> items
) {
}
