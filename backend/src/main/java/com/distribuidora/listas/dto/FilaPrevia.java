package com.distribuidora.listas.dto;

import java.math.BigDecimal;

/** Una fila de la lista a importar comparada con lo que ya teníamos en el catálogo. */
public record FilaPrevia(
        String rubro,
        int numeroFila,
        Long productoId,
        String codigoBarras,
        String descripcion,
        String nombreActual,
        String nombreProveedorAnterior,
        String presentacion,
        int unidadesPorBulto,
        Integer unidadesPorBultoAnterior,
        BigDecimal costoUnitario,
        BigDecimal costoAnterior,
        boolean stockProveedor
) {
}
