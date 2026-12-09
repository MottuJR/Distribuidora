-- Lo que se rompió en el reparto: se le saca al pedido (el cliente no lo paga) y cuenta como pérdida al costo.
CREATE TABLE roturas_pedido (
    id               BIGSERIAL      PRIMARY KEY,
    pedido_id        BIGINT         NOT NULL REFERENCES pedidos (id) ON DELETE CASCADE,
    producto_id      BIGINT         NOT NULL REFERENCES productos (id),
    item_lista_id    BIGINT         REFERENCES items_lista (id),
    desde_stock      BOOLEAN        NOT NULL,
    descripcion      VARCHAR(200)   NOT NULL,
    presentacion     VARCHAR(60),
    unidades_por_bulto INTEGER      NOT NULL,
    unidades         INTEGER        NOT NULL,
    precio_unitario  NUMERIC(14, 2) NOT NULL,
    costo_unitario   NUMERIC(14, 4) NOT NULL,
    motivo           VARCHAR(300)   NOT NULL,
    usuario_id       BIGINT         REFERENCES usuarios (id),
    fecha            TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_roturas_unidades CHECK (unidades > 0),
    CONSTRAINT chk_roturas_origen CHECK (desde_stock = (item_lista_id IS NULL))
);
CREATE INDEX idx_roturas_pedido ON roturas_pedido (pedido_id);

-- Lo que cuenta como gasto en Reportes: gastos no anulados, consumos bonificados a empleados (al costo), las
-- pérdidas de mercadería del depósito (pérdidas + faltantes − sobrantes) y lo roto en el reparto, al costo.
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
WHERE m.tipo = 'AJUSTE' AND m.tipo_ajuste IN ('PERDIDA', 'FALTANTE', 'SOBRANTE')
UNION ALL
SELECT ((r.fecha AT TIME ZONE 'UTC') AT TIME ZONE 'America/Argentina/Buenos_Aires')::date, 'Pérdidas de mercadería',
       round(r.unidades * r.costo_unitario, 2)::numeric(14,2)
FROM roturas_pedido r;
