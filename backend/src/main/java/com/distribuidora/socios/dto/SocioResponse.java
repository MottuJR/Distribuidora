package com.distribuidora.socios.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * saldo: positivo = nos debe, negativo = le debemos (0 para los dueños, que no llevan saldo).
 * cobradoEnCuentas: lo que entró de clientes a sus cuentas (también para los dueños, como dato).
 */
public record SocioResponse(Long id, String nombre, String telefono, String notas, boolean esDueno, boolean activo,
                            List<String> cuentas, BigDecimal cobradoEnCuentas, BigDecimal saldo) {
}
