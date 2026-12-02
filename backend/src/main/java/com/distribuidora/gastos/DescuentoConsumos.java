package com.distribuidora.gastos;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo implementa el módulo de empleados: al pagarle a un empleado se le pueden descontar consumos
 * pendientes, y si el pago se anula vuelven a quedar pendientes. Así gastos no depende de empleados.
 */
public interface DescuentoConsumos {

    /** Marca los consumos como descontados en este pago y devuelve el total descontado. */
    BigDecimal descontar(Long gastoId, Long empleadoId, List<Long> consumoIds, String emailUsuario);

    /** El pago se anuló: sus consumos vuelven a estar pendientes. */
    void liberar(Long gastoId, String emailUsuario);
}
