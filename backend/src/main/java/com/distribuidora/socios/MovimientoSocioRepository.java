package com.distribuidora.socios;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/**
 * Los movimientos cargados a mano y, con SQL de solo lectura, lo que se suma solo: los cobros por
 * transferencia a las cuentas del socio y los gastos pagados por transferencia desde ellas (sin
 * depender de los módulos de cobros y gastos).
 */
public interface MovimientoSocioRepository extends JpaRepository<MovimientoSocio, Long> {

    @Query("select m from MovimientoSocio m join fetch m.usuario where m.socio.id = :socioId")
    List<MovimientoSocio> deSocio(Long socioId);

    /** id medio, id cobro, fecha, monto, cuenta, cliente, quién cobró, comprobante, anulado, motivo (también los anulados, para que quede el registro). */
    @Query(value = """
            select m.id, c.id as cobro_id, c.fecha, m.monto, cd.nombre as cuenta, cl.nombre as cliente, u.nombre as usuario, m.comprobante_id, m.anulado, m.motivo_anulacion
            from medios_cobro m
            join cobros c on c.id = m.cobro_id
            join cuentas_destino cd on cd.id = m.cuenta_destino_id
            join clientes cl on cl.id = c.cliente_id
            join usuarios u on u.id = c.usuario_id
            where cd.socio_id = :socioId and m.tipo = 'TRANSFERENCIA'
            """, nativeQuery = true)
    List<Object[]> cobrosEnCuentas(Long socioId);

    /** id gasto, fecha, lo pagado (sin lo descontado de consumos), cuenta, categoría, descripción, quién lo cargó, anulado, motivo, comprobante. */
    @Query(value = """
            select g.id, g.fecha, g.monto - g.descuento_consumos as pagado, cd.nombre as cuenta, cat.nombre as categoria,
                   g.descripcion, u.nombre as usuario, g.anulado, g.motivo_anulacion, g.comprobante_id
            from gastos g
            join cuentas_destino cd on cd.id = g.cuenta_id
            join categorias_gasto cat on cat.id = g.categoria_id
            join usuarios u on u.id = g.usuario_id
            where cd.socio_id = :socioId and g.medio = 'TRANSFERENCIA'
              and g.monto - g.descuento_consumos > 0
            """, nativeQuery = true)
    List<Object[]> gastosDesdeCuentas(Long socioId);

    /** Por socio: lo cobrado en sus cuentas, lo gastado desde ellas y el neto de lo cargado a mano (+ nos debe). */
    @Query(value = """
            select s.id,
                   coalesce((select sum(m.monto) from medios_cobro m join cobros c on c.id = m.cobro_id
                             join cuentas_destino cd on cd.id = m.cuenta_destino_id
                             where cd.socio_id = s.id and m.tipo = 'TRANSFERENCIA' and not m.anulado), 0) as cobrado,
                   coalesce((select sum(g.monto - g.descuento_consumos) from gastos g
                             join cuentas_destino cd on cd.id = g.cuenta_id
                             where cd.socio_id = s.id and g.medio = 'TRANSFERENCIA' and not g.anulado), 0) as gastado,
                   coalesce((select sum(case when ms.tipo = 'DEVOLUCION' then ms.monto else -ms.monto end)
                             from movimientos_socio ms where ms.socio_id = s.id and not ms.anulado), 0) as manual
            from socios s
            """, nativeQuery = true)
    List<Object[]> totalesPorSocio();

    /** socio, nombre de la cuenta: las cuentas para transferencias de cada socio. */
    @Query(value = "select socio_id, nombre from cuentas_destino where socio_id is not null order by nombre", nativeQuery = true)
    List<Object[]> cuentasDeSocios();
}
