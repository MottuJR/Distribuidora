package com.distribuidora.reportes;

import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.reportes.dto.Agrupacion;
import com.distribuidora.reportes.dto.Reporte;
import com.distribuidora.reportes.dto.Reporte.CambioCosto;
import com.distribuidora.reportes.dto.Reporte.EnStock;
import com.distribuidora.reportes.dto.Reporte.Grupo;
import com.distribuidora.reportes.dto.Reporte.MasBarato;
import com.distribuidora.reportes.dto.Reporte.Periodo;
import com.distribuidora.reportes.dto.Reporte.ProductoVendido;
import com.distribuidora.reportes.dto.Reporte.Totales;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reportes para el dueño. Son consultas de solo lectura que cruzan varios módulos (pedidos,
 * cobros, listas, stock), por eso van en SQL directo en vez de pasar por cada servicio.
 * Las fechas se guardan en UTC y se agrupan por día de Argentina.
 */
@Service
public class ReporteService {

    /** Fecha/hora local (Argentina) de una columna TIMESTAMP guardada en UTC. */
    private static final String LOCAL = "((%s AT TIME ZONE 'UTC') AT TIME ZONE 'America/Argentina/Buenos_Aires')";

    private static final String VENTAS = """
            FROM items_pedido i
            JOIN pedidos p ON p.id = i.pedido_id
            WHERE p.estado <> 'CANCELADO' AND %s::date BETWEEN :desde AND :hasta
            """.formatted(LOCAL.formatted("p.fecha"));

    private static final String GANANCIA = "(i.subtotal - i.costo_unitario * i.cantidad_total)";

    private final NamedParameterJdbcTemplate jdbc;

    public ReporteService(DataSource dataSource) {
        this.jdbc = new NamedParameterJdbcTemplate(dataSource);
    }

    @Transactional(readOnly = true)
    public Reporte generar(LocalDate desde, LocalDate hasta, Agrupacion agrupacion) {
        if (desde.isAfter(hasta)) {
            throw new ValidacionNegocioException("La fecha desde es posterior a la fecha hasta");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) > 800) {
            throw new ValidacionNegocioException("Elegí un período de hasta dos años");
        }
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("desde", desde).addValue("hasta", hasta).addValue("unidad", agrupacion.sql());

        List<ProductoVendido> productos = productos(p);
        List<Grupo> cobros = cobrosPorDestino(p);
        BigDecimal cobrado = cobros.stream().map(Grupo::vendido).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<EnStock> stock = stock(p);
        List<Grupo> gastos = gastosPorCategoria(p);
        BigDecimal gastado = gastos.stream().map(Grupo::vendido).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Reporte(desde, hasta, agrupacion, totales(p, cobrado, stock, gastado), serie(p), productos,
                agrupado(p, "coalesce(cat.nombre, 'Sin categoría')",
                        "JOIN productos pr ON pr.id = i.producto_id LEFT JOIN categorias cat ON cat.id = pr.categoria_id", 50),
                agrupado(p, "prov.nombre",
                        "JOIN productos pr ON pr.id = i.producto_id JOIN proveedores prov ON prov.id = pr.proveedor_id", 50),
                agrupado(p, "c.nombre", "JOIN clientes c ON c.id = p.cliente_id", 15),
                agrupado(p, "u.nombre", "JOIN usuarios u ON u.id = p.vendedor_id", 50),
                cobros, gastos, cambiosDeCosto(p), masBarato(p), stock);
    }

    private Totales totales(MapSqlParameterSource p, BigDecimal cobrado, List<EnStock> stock, BigDecimal gastos) {
        return jdbc.queryForObject("""
                SELECT coalesce(sum(i.subtotal), 0) AS vendido,
                       coalesce(sum(i.costo_unitario * i.cantidad_total), 0) AS costo,
                       count(DISTINCT p.id) AS pedidos, count(DISTINCT p.cliente_id) AS clientes,
                       coalesce(sum(i.cantidad_total), 0) AS unidades
                """ + "FROM pedidos p JOIN items_pedido i ON i.pedido_id = p.id WHERE p.estado <> 'CANCELADO' AND "
                + LOCAL.formatted("p.fecha") + "::date BETWEEN :desde AND :hasta", p, (rs, n) -> {
            BigDecimal vendido = plata(rs, "vendido");
            BigDecimal costo = plata(rs, "costo");
            return new Totales(vendido, costo, vendido.subtract(costo), rs.getLong("pedidos"), rs.getLong("clientes"),
                    rs.getLong("unidades"), cobrado,
                    stock.stream().map(EnStock::valorCosto).reduce(BigDecimal.ZERO, BigDecimal::add), gastos,
                    vendido.subtract(costo).subtract(gastos));
        });
    }

    /** Un punto por día/semana/mes del período, aunque no haya ventas (para que el gráfico no salte). */
    private List<Periodo> serie(MapSqlParameterSource p) {
        String periodoVenta = "date_trunc(:unidad, " + LOCAL.formatted("p.fecha") + ")::date";
        String periodoCobro = "date_trunc(:unidad, " + LOCAL.formatted("c.fecha") + ")::date";
        return jdbc.query("""
                WITH periodos AS (
                    SELECT generate_series(date_trunc(:unidad, CAST(:desde AS timestamp)), CAST(:hasta AS timestamp),
                                           CAST('1 ' || :unidad AS interval))::date AS inicio
                ), ventas AS (
                    SELECT %s AS inicio, sum(i.subtotal) AS vendido, sum(i.costo_unitario * i.cantidad_total) AS costo,
                           count(DISTINCT p.id) AS pedidos
                    %s
                    GROUP BY 1
                ), cobrado AS (
                    SELECT %s AS inicio, sum(c.total) AS cobrado
                    FROM cobros c
                    WHERE NOT c.anulado AND %s::date BETWEEN :desde AND :hasta
                    GROUP BY 1
                ), gastado AS (
                    SELECT date_trunc(:unidad, g.fecha)::date AS inicio, sum(g.monto) AS gastos
                    FROM gastos g
                    WHERE NOT g.anulado AND g.fecha BETWEEN :desde AND :hasta
                    GROUP BY 1
                )
                SELECT pe.inicio, coalesce(ga.gastos, 0) AS gastos, coalesce(v.vendido, 0) AS vendido, coalesce(v.costo, 0) AS costo,
                       coalesce(v.pedidos, 0) AS pedidos, coalesce(co.cobrado, 0) AS cobrado
                FROM periodos pe
                LEFT JOIN ventas v ON v.inicio = pe.inicio
                LEFT JOIN cobrado co ON co.inicio = pe.inicio
                LEFT JOIN gastado ga ON ga.inicio = pe.inicio
                ORDER BY pe.inicio
                """.formatted(periodoVenta, VENTAS, periodoCobro, LOCAL.formatted("c.fecha")), p, (rs, n) -> {
            BigDecimal vendido = plata(rs, "vendido");
            BigDecimal costo = plata(rs, "costo");
            BigDecimal gastos = plata(rs, "gastos");
            return new Periodo(rs.getDate("inicio").toLocalDate(), vendido, costo, vendido.subtract(costo),
                    plata(rs, "cobrado"), rs.getLong("pedidos"), gastos, vendido.subtract(costo).subtract(gastos));
        });
    }

    private List<ProductoVendido> productos(MapSqlParameterSource p) {
        return jdbc.query("""
                SELECT pr.id, pr.nombre, pr.presentacion, prov.nombre AS proveedor, cat.nombre AS categoria,
                       sum(i.cantidad_total) AS unidades, sum(i.subtotal) AS vendido,
                       sum(i.costo_unitario * i.cantidad_total) AS costo, count(DISTINCT p.id) AS pedidos,
                       count(DISTINCT p.cliente_id) AS clientes,
                       count(DISTINCT date_trunc('week', %s)) AS semanas
                %s
                GROUP BY pr.id, pr.nombre, pr.presentacion, prov.nombre, cat.nombre
                ORDER BY vendido DESC
                LIMIT 300
                """.formatted(LOCAL.formatted("p.fecha"), conJoins("""
                JOIN productos pr ON pr.id = i.producto_id
                JOIN proveedores prov ON prov.id = pr.proveedor_id
                LEFT JOIN categorias cat ON cat.id = pr.categoria_id
                """)), p, (rs, n) -> {
            BigDecimal vendido = plata(rs, "vendido");
            BigDecimal costo = plata(rs, "costo");
            return new ProductoVendido(rs.getLong("id"), rs.getString("nombre"), rs.getString("presentacion"),
                    rs.getString("proveedor"), rs.getString("categoria"), rs.getLong("unidades"), vendido, costo,
                    vendido.subtract(costo), rs.getLong("pedidos"), rs.getLong("clientes"), rs.getLong("semanas"));
        });
    }

    private List<Grupo> agrupado(MapSqlParameterSource p, String nombre, String joins, int limite) {
        String desdeVentas = conJoins(joins);
        return jdbc.query("SELECT " + nombre + " AS nombre, sum(i.subtotal) AS vendido, sum(" + GANANCIA + ") AS ganancia, "
                        + "count(DISTINCT p.id) AS pedidos " + desdeVentas + " GROUP BY 1 ORDER BY vendido DESC LIMIT " + limite,
                p, (rs, n) -> new Grupo(rs.getString("nombre"), plata(rs, "vendido"), plata(rs, "ganancia"),
                        rs.getLong("pedidos")));
    }

    /** Lo cobrado por destino: efectivo o cada cuenta de transferencia. En Grupo.vendido va el monto. */
    private List<Grupo> cobrosPorDestino(MapSqlParameterSource p) {
        return jdbc.query("""
                SELECT CASE WHEN m.tipo = 'EFECTIVO' THEN 'Efectivo' ELSE cd.nombre END AS nombre,
                       sum(m.monto) AS monto, count(DISTINCT c.id) AS cobros
                FROM medios_cobro m
                JOIN cobros c ON c.id = m.cobro_id
                LEFT JOIN cuentas_destino cd ON cd.id = m.cuenta_destino_id
                WHERE NOT c.anulado AND %s::date BETWEEN :desde AND :hasta
                GROUP BY 1
                ORDER BY monto DESC
                """.formatted(LOCAL.formatted("c.fecha")), p,
                (rs, n) -> new Grupo(rs.getString("nombre"), plata(rs, "monto"), BigDecimal.ZERO, rs.getLong("cobros")));
    }

    private List<Grupo> gastosPorCategoria(MapSqlParameterSource p) {
        return jdbc.query("""
                SELECT cg.nombre, sum(g.monto) AS monto, count(*) AS cantidad
                FROM gastos g JOIN categorias_gasto cg ON cg.id = g.categoria_id
                WHERE NOT g.anulado AND g.fecha BETWEEN :desde AND :hasta
                GROUP BY cg.nombre
                ORDER BY monto DESC
                """, p, (rs, n) -> new Grupo(rs.getString("nombre"), plata(rs, "monto"), BigDecimal.ZERO, rs.getLong("cantidad")));
    }

    /** Lista vigente contra la lista anterior del mismo proveedor: qué subió y qué bajó esta semana. */
    private List<CambioCosto> cambiosDeCosto(MapSqlParameterSource p) {
        Map<Long, Long> vendidas = unidadesVendidasPorProducto(p);
        return jdbc.query("""
                SELECT pr.id, pr.nombre, il.presentacion, prov.nombre AS proveedor,
                       ant.costo_unitario AS anterior, il.costo_unitario AS actual
                FROM items_lista il
                JOIN listas_proveedor l ON l.id = il.lista_id AND l.estado = 'VIGENTE'
                JOIN productos pr ON pr.id = il.producto_id
                JOIN proveedores prov ON prov.id = l.proveedor_id
                JOIN LATERAL (
                    SELECT ia.costo_unitario
                    FROM items_lista ia
                    JOIN listas_proveedor la ON la.id = ia.lista_id
                    WHERE ia.producto_id = il.producto_id AND la.proveedor_id = l.proveedor_id AND la.id <> l.id
                      AND la.fecha_carga < l.fecha_carga
                    ORDER BY la.fecha_carga DESC
                    LIMIT 1
                ) ant ON ant.costo_unitario <> il.costo_unitario AND ant.costo_unitario > 0
                ORDER BY abs(il.costo_unitario / ant.costo_unitario - 1) DESC
                LIMIT 300
                """, p, (rs, n) -> {
            BigDecimal anterior = rs.getBigDecimal("anterior");
            BigDecimal actual = rs.getBigDecimal("actual");
            BigDecimal variacion = actual.subtract(anterior).multiply(BigDecimal.valueOf(100))
                    .divide(anterior, 1, RoundingMode.HALF_UP);
            long id = rs.getLong("id");
            return new CambioCosto(id, rs.getString("nombre"), rs.getString("presentacion"), rs.getString("proveedor"),
                    anterior, actual, variacion, vendidas.getOrDefault(id, 0L));
        });
    }

    /** Mismo código de barras en otra lista vigente a menor costo, para lo que se vendió en el período. */
    private List<MasBarato> masBarato(MapSqlParameterSource p) {
        return jdbc.query("""
                WITH vendidos AS (
                    SELECT i.producto_id, sum(i.cantidad_total) AS unidades
                    %s
                    GROUP BY i.producto_id
                ), vigentes AS (
                    SELECT pr.id AS producto_id, pr.codigo_barras, pr.nombre, prov.nombre AS proveedor, il.costo_unitario
                    FROM items_lista il
                    JOIN listas_proveedor l ON l.id = il.lista_id AND l.estado = 'VIGENTE'
                    JOIN productos pr ON pr.id = il.producto_id
                    JOIN proveedores prov ON prov.id = l.proveedor_id
                )
                SELECT DISTINCT ON (a.producto_id) a.codigo_barras, a.nombre, a.proveedor, a.costo_unitario AS costo,
                       b.proveedor AS otro, b.costo_unitario AS otro_costo, v.unidades
                FROM vendidos v
                JOIN vigentes a ON a.producto_id = v.producto_id
                JOIN vigentes b ON b.codigo_barras = a.codigo_barras AND b.producto_id <> a.producto_id
                                 AND b.costo_unitario < a.costo_unitario
                ORDER BY a.producto_id, b.costo_unitario
                """.formatted(VENTAS), p, (rs, n) -> {
            BigDecimal costo = rs.getBigDecimal("costo");
            BigDecimal otro = rs.getBigDecimal("otro_costo");
            long unidades = rs.getLong("unidades");
            return new MasBarato(rs.getString("codigo_barras"), rs.getString("nombre"), rs.getString("proveedor"), costo,
                    rs.getString("otro"), otro, unidades,
                    costo.subtract(otro).multiply(BigDecimal.valueOf(unidades)).setScale(2, RoundingMode.HALF_UP));
        }).stream().sorted((x, y) -> y.ahorroPosible().compareTo(x.ahorroPosible())).toList();
    }

    private List<EnStock> stock(MapSqlParameterSource p) {
        Map<Long, Long> vendidas = unidadesVendidasPorProducto(p);
        return jdbc.query("""
                SELECT s.producto_id, pr.nombre, prov.nombre AS proveedor, s.cantidad, s.cantidad * s.costo_unitario AS valor
                FROM stock s
                JOIN productos pr ON pr.id = s.producto_id
                JOIN proveedores prov ON prov.id = pr.proveedor_id
                WHERE s.cantidad > 0
                ORDER BY valor DESC
                """, p, (rs, n) -> new EnStock(rs.getLong("producto_id"), rs.getString("nombre"), rs.getString("proveedor"),
                rs.getInt("cantidad"), plata(rs, "valor"), vendidas.getOrDefault(rs.getLong("producto_id"), 0L)));
    }

    private Map<Long, Long> unidadesVendidasPorProducto(MapSqlParameterSource p) {
        Map<Long, Long> vendidas = new HashMap<>();
        jdbc.query("SELECT i.producto_id, sum(i.cantidad_total) AS unidades " + VENTAS + " GROUP BY i.producto_id", p,
                rs -> {
                    vendidas.put(rs.getLong("producto_id"), rs.getLong("unidades"));
                });
        return vendidas;
    }

    /** El FROM de ventas con más JOINs antes del WHERE. */
    private static String conJoins(String joins) {
        return VENTAS.replaceFirst("WHERE", java.util.regex.Matcher.quoteReplacement(joins) + " WHERE");
    }

    private static BigDecimal plata(ResultSet rs, String columna) throws SQLException {
        BigDecimal v = rs.getBigDecimal(columna);
        return v == null ? BigDecimal.ZERO.setScale(2) : v.setScale(2, RoundingMode.HALF_UP);
    }
}
