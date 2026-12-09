package com.distribuidora.notascredito.dto;

import java.math.BigDecimal;

/** Una línea de un pedido entregado y cuántas unidades todavía se pueden devolver en una nota de crédito. */
public record LineaAcreditable(String clave, String descripcion, String presentacion, int vendidas, int disponibles,
                               BigDecimal precioUnitario) {
}
