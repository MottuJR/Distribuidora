package com.distribuidora.stock.dto;

import com.distribuidora.stock.TipoAjusteStock;
import com.distribuidora.stock.TipoMovimientoStock;

import java.time.Instant;

public record MovimientoStockResponse(Long id, Instant fecha, TipoMovimientoStock tipo, int cantidad, int saldo,
                                      Long compraId, Long pedidoId, String motivo, String usuarioNombre,
                                      TipoAjusteStock tipoAjuste) {
}
