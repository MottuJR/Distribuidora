package com.distribuidora.cobros.dto;

import java.util.List;

public record CuentaCorrienteResponse(SaldoClienteResponse saldo, List<MovimientoCuentaResponse> movimientos) {
}
