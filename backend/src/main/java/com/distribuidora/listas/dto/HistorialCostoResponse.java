package com.distribuidora.listas.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record HistorialCostoResponse(Long listaId, Instant fechaCarga, String descripcion, int unidadesPorBulto,
                                     BigDecimal costoUnitario) {
}
