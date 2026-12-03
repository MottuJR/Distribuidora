-- Cada ajuste a mano del depósito dice qué fue, para que las pérdidas cuenten en la plata:
--   PERDIDA (rotura, vencido, robo) y FALTANTE (al contar hay menos) restan; SOBRANTE (al contar hay más) suma;
--   STOCK_INICIAL (ya estaba en el depósito) y ERROR_CARGA (se anotó mal) solo corrigen la cantidad.
-- Se guarda el costo de ese momento para valuarlo.
ALTER TABLE movimientos_stock ADD COLUMN tipo_ajuste VARCHAR(20);
ALTER TABLE movimientos_stock ADD COLUMN costo_unitario NUMERIC(14, 4);

-- Los ajustes que ya estaban no cambian los números: los que entraron eran mercadería que ya estaba; los que
-- salieron quedan como corrección (se pueden reclasificar).
UPDATE movimientos_stock SET tipo_ajuste = CASE WHEN cantidad > 0 THEN 'STOCK_INICIAL' ELSE 'ERROR_CARGA' END
WHERE tipo = 'AJUSTE';
UPDATE movimientos_stock m SET costo_unitario = s.costo_unitario
FROM stock s WHERE s.producto_id = m.producto_id AND m.tipo = 'AJUSTE';

ALTER TABLE movimientos_stock ADD CONSTRAINT chk_movimientos_stock_tipo_ajuste CHECK (
    (tipo = 'AJUSTE' AND tipo_ajuste IN ('PERDIDA', 'FALTANTE', 'SOBRANTE', 'STOCK_INICIAL', 'ERROR_CARGA'))
    OR (tipo <> 'AJUSTE' AND tipo_ajuste IS NULL));

-- Lo que cuenta como gasto en Reportes: gastos no anulados, consumos bonificados a empleados (al costo) y las
-- pérdidas de mercadería del depósito (pérdidas + faltantes − sobrantes, al costo).
CREATE OR REPLACE VIEW gastos_efectivos AS
SELECT g.fecha, cg.nombre AS categoria, g.monto
FROM gastos g JOIN categorias_gasto cg ON cg.id = g.categoria_id
WHERE NOT g.anulado
UNION ALL
SELECT c.resuelto_el, 'Consumos bonificados', c.total_costo
FROM consumos_empleado c
WHERE c.estado = 'BONIFICADO'
UNION ALL
SELECT ((m.fecha AT TIME ZONE 'UTC') AT TIME ZONE 'America/Argentina/Buenos_Aires')::date, 'Pérdidas de mercadería',
       round(-m.cantidad * m.costo_unitario, 2)::numeric(14,2)
FROM movimientos_stock m
WHERE m.tipo = 'AJUSTE' AND m.tipo_ajuste IN ('PERDIDA', 'FALTANTE', 'SOBRANTE');
