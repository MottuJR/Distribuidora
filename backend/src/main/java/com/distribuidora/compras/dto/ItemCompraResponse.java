package com.distribuidora.compras.dto;

import com.distribuidora.pedidos.dto.LineaDeItem;

import java.math.BigDecimal;
import java.util.List;

/**
 * Un producto de la compra. diferencia = unidades compradas - unidades pedidas:
 * positiva es lo que sobra (va a stock), negativa lo que falta (hay que recortar pedidos).
 */
public record ItemCompraResponse(
        Long itemListaId,
        String codigoBarras,
        String nombre,
        String presentacion,
        String rubro,
        int unidadesPorBulto,
        long unidadesPedidas,
        long bultosSugeridos,
        int bultos,
        long unidadesCompradas,
        long diferencia,
        BigDecimal costoUnitario,
        BigDecimal costoTotal,
        List<LineaDeItem> pedidos
) {
}
