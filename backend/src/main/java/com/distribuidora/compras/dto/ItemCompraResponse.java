package com.distribuidora.compras.dto;

import com.distribuidora.compras.DestinoExtra;
import com.distribuidora.pedidos.dto.LineaDeItem;

import java.math.BigDecimal;
import java.util.List;

/**
 * Un producto de la compra. diferencia = unidades compradas - unidades pedidas:
 * positiva es lo que sobra (va a stock), negativa lo que falta (hay que recortar pedidos).
 *
 * <p>Recepción (null/0 mientras no se cargó): unidadesRecibidas es lo que llegó; faltaParaClientes,
 * lo pedido que no llegó (hay que sacárselo a algún pedido); extra, lo que vino de más sobre lo
 * comprado (se decide si queda o se devuelve); aStock, lo que va a entrar al depósito al cerrar.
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
        List<LineaDeItem> pedidos,
        Integer unidadesRecibidas,
        BigDecimal costoRemito,
        DestinoExtra destinoExtra,
        long faltaParaClientes,
        long extra,
        long aStock,
        /** Proveedores que venden por unidad: unidades sueltas además de los bultos, y las sugeridas. */
        int unidadesSueltas,
        long sueltasSugeridas,
        Long productoId,
        /** Lo que el proveedor cobró en el remito y no mandó (va a la nota de crédito). */
        int cobradoSinMandar
) {
}
