-- Notas de crédito a clientes: bajan su cuenta corriente y lo vendido. Pueden llevar productos de un pedido entregado
-- (devolución: cada uno vuelve al depósito o se pierde) y/o un monto libre (descuento, error de precio).
CREATE TABLE notas_credito (
    id                BIGSERIAL      PRIMARY KEY,
    cliente_id        BIGINT         NOT NULL REFERENCES clientes (id),
    pedido_id         BIGINT         REFERENCES pedidos (id),
    fecha             TIMESTAMP      NOT NULL DEFAULT now(),
    motivo            VARCHAR(30)    NOT NULL,
    detalle           VARCHAR(300),
    monto_libre       NUMERIC(14, 2) NOT NULL DEFAULT 0,
    total             NUMERIC(14, 2) NOT NULL,
    usuario_id        BIGINT         NOT NULL REFERENCES usuarios (id),
    anulada           BOOLEAN        NOT NULL DEFAULT FALSE,
    motivo_anulacion  VARCHAR(300),
    anulada_por       BIGINT         REFERENCES usuarios (id),
    CONSTRAINT chk_notas_credito_motivo CHECK (motivo IN ('DEVOLUCION', 'MERCADERIA_DANADA', 'DESCUENTO', 'ERROR_PRECIO', 'OTRO')),
    CONSTRAINT chk_notas_credito_montos CHECK (monto_libre >= 0 AND total > 0)
);
CREATE INDEX idx_notas_credito_cliente ON notas_credito (cliente_id);
CREATE INDEX idx_notas_credito_pedido ON notas_credito (pedido_id);

CREATE TABLE items_nota_credito (
    id               BIGSERIAL      PRIMARY KEY,
    nota_id          BIGINT         NOT NULL REFERENCES notas_credito (id) ON DELETE CASCADE,
    clave            VARCHAR(30)    NOT NULL,
    producto_id      BIGINT         NOT NULL REFERENCES productos (id),
    descripcion      VARCHAR(200)   NOT NULL,
    presentacion     VARCHAR(60),
    unidades_por_bulto INTEGER      NOT NULL,
    unidades         INTEGER        NOT NULL,
    precio_unitario  NUMERIC(14, 2) NOT NULL,
    costo_unitario   NUMERIC(14, 4) NOT NULL,
    subtotal         NUMERIC(14, 2) NOT NULL,
    destino          VARCHAR(10)    NOT NULL,
    CONSTRAINT chk_items_nc_unidades CHECK (unidades > 0),
    CONSTRAINT chk_items_nc_destino CHECK (destino IN ('DEPOSITO', 'PERDIDA'))
);
CREATE INDEX idx_items_nota_credito ON items_nota_credito (nota_id);

-- Lo devuelto que vuelve al depósito entra como movimiento DEVOLUCION.
ALTER TABLE movimientos_stock DROP CONSTRAINT chk_movimientos_stock_tipo;
ALTER TABLE movimientos_stock ADD CONSTRAINT chk_movimientos_stock_tipo
    CHECK (tipo IN ('COMPRA', 'PEDIDO', 'AJUSTE', 'CONSUMO', 'DEVOLUCION'));

-- Las líneas de venta para Reportes: lo de los pedidos no cancelados (a la fecha del pedido) menos las notas de
-- crédito vigentes (a su fecha): los productos devueltos en negativo y el monto libre como una línea sin producto.
CREATE VIEW lineas_venta AS
SELECT p.id AS pedido_id, p.cliente_id, p.vendedor_id, p.fecha, i.producto_id, i.cantidad_total,
       i.subtotal, i.costo_unitario * i.cantidad_total AS costo
FROM items_pedido i JOIN pedidos p ON p.id = i.pedido_id
WHERE p.estado <> 'CANCELADO'
UNION ALL
SELECT NULL, n.cliente_id, ped.vendedor_id, n.fecha, it.producto_id, -it.unidades,
       -it.subtotal, -(it.costo_unitario * it.unidades)
FROM items_nota_credito it JOIN notas_credito n ON n.id = it.nota_id LEFT JOIN pedidos ped ON ped.id = n.pedido_id
WHERE NOT n.anulada
UNION ALL
SELECT NULL, n.cliente_id, ped.vendedor_id, n.fecha, NULL, 0, -n.monto_libre, 0
FROM notas_credito n LEFT JOIN pedidos ped ON ped.id = n.pedido_id
WHERE NOT n.anulada AND n.monto_libre > 0;

-- Gastos: se suma lo devuelto que no vuelve al depósito (se tira), al costo.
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
FROM roturas_pedido r
UNION ALL
SELECT ((n.fecha AT TIME ZONE 'UTC') AT TIME ZONE 'America/Argentina/Buenos_Aires')::date, 'Pérdidas de mercadería',
       round(it.unidades * it.costo_unitario, 2)::numeric(14,2)
FROM items_nota_credito it JOIN notas_credito n ON n.id = it.nota_id
WHERE NOT n.anulada AND it.destino = 'PERDIDA';
