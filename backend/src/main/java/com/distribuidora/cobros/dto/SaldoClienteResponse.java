package com.distribuidora.cobros.dto;

import java.math.BigDecimal;

/** saldo = entregado - cobrado - notas de crédito. Positivo: el cliente debe. Negativo: tiene saldo a favor. */
public record SaldoClienteResponse(Long clienteId, BigDecimal totalEntregado, BigDecimal totalCobrado,
                                   BigDecimal totalNotasCredito, BigDecimal saldo) {
}
