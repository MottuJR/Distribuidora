package com.distribuidora.cobros.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Una fila de la cuenta corriente: un pedido entregado (debe) o un cobro (haber), con el saldo acumulado.
 * usuarioNombre: en un cobro, quién cobró; en un pedido, el vendedor que lo tomó.
 */
public record MovimientoCuentaResponse(Instant fecha, String tipo, Long referenciaId, String descripcion,
                                       BigDecimal debe, BigDecimal haber, BigDecimal saldo, String usuarioNombre) {
}
