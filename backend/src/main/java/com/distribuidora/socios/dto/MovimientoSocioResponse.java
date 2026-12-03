package com.distribuidora.socios.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Una fila de la cuenta de un socio. origen: COBRO (un cliente le transfirió), GASTO (pagó un gasto
 * desde su cuenta) o el tipo cargado a mano (PRESTAMO, DEVOLUCION, ENTREGA_COBRADO, PAGO_GASTO).
 * debe suma a lo que nos debe; haber suma a lo que le debemos. saldo: acumulado (+ nos debe).
 * movimientoId: solo en lo cargado a mano (se puede anular); referenciaId: el cobro o el gasto.
 * comprobanteId: el de la transferencia (del cobro o del movimiento a mano), si se adjuntó.
 */
public record MovimientoSocioResponse(LocalDate fecha, String origen, Long movimientoId, Long referenciaId,
                                      String descripcion, String medio, BigDecimal debe, BigDecimal haber,
                                      BigDecimal saldo, String usuarioNombre, boolean anulado, String motivoAnulacion,
                                      Long comprobanteId) {
}
