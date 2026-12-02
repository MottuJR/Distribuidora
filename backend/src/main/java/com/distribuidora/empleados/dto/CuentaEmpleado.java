package com.distribuidora.empleados.dto;

import com.distribuidora.gastos.dto.GastoResponse;

import java.math.BigDecimal;
import java.util.List;

/**
 * Historial del empleado: lo que se le pagó y lo que sacó. Los totales "del mes" son del mes en curso
 * (sin anulados); totalPendiente es lo que todavía debe de consumos.
 */
public record CuentaEmpleado(EmpleadoResponse empleado, List<GastoResponse> pagos, List<ConsumoResponse> consumos,
                             BigDecimal pagadoEsteMes, BigDecimal adelantosEsteMes, BigDecimal consumidoEsteMes) {
}
