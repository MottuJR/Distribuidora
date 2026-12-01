package com.distribuidora.catalogo;

import java.math.BigDecimal;

/** Una fila ya validada de la lista de un proveedor (lo que el catálogo necesita para dar de alta/actualizar). */
public record FilaLista(
        int numeroFila,
        String codigoBarras,
        String descripcion,
        String presentacion,
        int unidadesPorBulto,
        BigDecimal costoUnitario
) {
}
