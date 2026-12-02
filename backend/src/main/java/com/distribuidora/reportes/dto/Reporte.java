package com.distribuidora.reportes.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Todo lo del período en una sola respuesta. Ventas = pedidos no cancelados, por fecha de toma;
 * ganancia = precio de venta − costo congelado en cada línea.
 */
public record Reporte(
        LocalDate desde,
        LocalDate hasta,
        Agrupacion agrupacion,
        Totales totales,
        List<Periodo> serie,
        List<ProductoVendido> productos,
        List<Grupo> categorias,
        List<Grupo> proveedores,
        List<Grupo> clientes,
        List<Grupo> vendedores,
        List<Grupo> cobrosPorDestino,
        /** En Grupo.vendido va el monto gastado y en pedidos la cantidad de gastos. */
        List<Grupo> gastosPorCategoria,
        List<CambioCosto> cambiosDeCosto,
        List<MasBarato> masBaratoEnOtroProveedor,
        List<EnStock> stock
) {

    public record Totales(BigDecimal vendido, BigDecimal costo, BigDecimal ganancia, long pedidos, long clientes,
                          long unidades, BigDecimal cobrado, BigDecimal valorStock, BigDecimal gastos, BigDecimal neto) {
    }

    /** inicio = primer día del día/semana/mes. */
    /** neto = ganancia − gastos del período. */
    public record Periodo(LocalDate inicio, BigDecimal vendido, BigDecimal costo, BigDecimal ganancia, BigDecimal cobrado,
                         long pedidos, BigDecimal gastos, BigDecimal neto) {
    }

    public record ProductoVendido(Long productoId, String nombre, String presentacion, String proveedor, String categoria,
                                  long unidades, BigDecimal vendido, BigDecimal costo, BigDecimal ganancia, long pedidos,
                                  long clientes, long semanas) {
    }

    /** Agrupado genérico (categoría, cliente, vendedor, cuenta). */
    public record Grupo(String nombre, BigDecimal vendido, BigDecimal ganancia, long pedidos) {
    }

    /** Producto de la lista vigente cuyo costo cambió respecto de la lista anterior del mismo proveedor. */
    public record CambioCosto(Long productoId, String nombre, String presentacion, String proveedor, BigDecimal costoAnterior,
                              BigDecimal costoActual, BigDecimal variacionPorcentaje, long unidadesVendidas) {
    }

    /** Lo vendido en el período que otro proveedor tiene más barato esta semana. */
    public record MasBarato(String codigoBarras, String nombre, String proveedor, BigDecimal costo, String otroProveedor,
                            BigDecimal otroCosto, long unidadesVendidas, BigDecimal ahorroPosible) {
    }

    /** Plata parada en el depósito y cuánto se vendió de ese producto en el período. */
    public record EnStock(Long productoId, String nombre, String proveedor, int cantidad, BigDecimal valorCosto,
                          long unidadesVendidas) {
    }
}
