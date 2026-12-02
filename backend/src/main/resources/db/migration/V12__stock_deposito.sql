-- Stock del depósito propio: lo que sobra de las compras (bultos enteros) y se vende aparte de la lista semanal.
-- Una fila por producto con lo disponible; cada cambio queda en movimientos_stock (saldo = cantidad después).
CREATE TABLE stock (
    producto_id         BIGINT         PRIMARY KEY REFERENCES productos (id),
    cantidad            INTEGER        NOT NULL,
    costo_unitario      NUMERIC(14, 4) NOT NULL,
    unidades_por_bulto  INTEGER        NOT NULL,
    presentacion        VARCHAR(60),
    updated_at          TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_stock_cantidad CHECK (cantidad >= 0),
    CONSTRAINT chk_stock_por_bulto CHECK (unidades_por_bulto > 0)
);

CREATE TABLE movimientos_stock (
    id           BIGSERIAL    PRIMARY KEY,
    producto_id  BIGINT       NOT NULL REFERENCES productos (id),
    fecha        TIMESTAMP    NOT NULL DEFAULT now(),
    tipo         VARCHAR(20)  NOT NULL,
    cantidad     INTEGER      NOT NULL,
    saldo        INTEGER      NOT NULL,
    compra_id    BIGINT       REFERENCES compras (id),
    pedido_id    BIGINT       REFERENCES pedidos (id),
    motivo       VARCHAR(300),
    usuario_id   BIGINT       REFERENCES usuarios (id),
    CONSTRAINT chk_movimientos_stock_tipo CHECK (tipo IN ('COMPRA', 'PEDIDO', 'AJUSTE')),
    CONSTRAINT chk_movimientos_stock_cantidad CHECK (cantidad <> 0)
);

CREATE INDEX idx_movimientos_stock_producto ON movimientos_stock (producto_id, fecha);

-- Líneas de pedido que salen del stock: no apuntan a una lista semanal.
ALTER TABLE items_pedido ALTER COLUMN item_lista_id DROP NOT NULL;
ALTER TABLE items_pedido ADD COLUMN desde_stock BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE items_pedido ADD CONSTRAINT chk_items_pedido_origen
    CHECK ((desde_stock AND item_lista_id IS NULL) OR (NOT desde_stock AND item_lista_id IS NOT NULL));
CREATE UNIQUE INDEX uq_items_pedido_stock ON items_pedido (pedido_id, producto_id) WHERE desde_stock;

-- Las compras ya confirmadas antes de este cambio: su sobrante entra al stock.
CREATE TEMPORARY TABLE sobrantes_previos AS
WITH pedidas AS (
    SELECT ip.item_lista_id, sum(ip.cantidad_total) AS unidades
    FROM items_pedido ip JOIN pedidos p ON p.id = ip.pedido_id
    WHERE p.estado <> 'CANCELADO'
    GROUP BY ip.item_lista_id
)
SELECT c.id AS compra_id, c.usuario_id, coalesce(c.fecha_confirmada, c.fecha) AS fecha, il.producto_id,
       il.costo_unitario, il.unidades_por_bulto, il.presentacion,
       ic.bultos * il.unidades_por_bulto - coalesce(pe.unidades, 0) AS sobrante
FROM compras c
JOIN items_compra ic ON ic.compra_id = c.id
JOIN items_lista il ON il.id = ic.item_lista_id
LEFT JOIN pedidas pe ON pe.item_lista_id = il.id
WHERE c.estado = 'CONFIRMADA' AND ic.bultos * il.unidades_por_bulto - coalesce(pe.unidades, 0) > 0;

INSERT INTO stock (producto_id, cantidad, costo_unitario, unidades_por_bulto, presentacion)
SELECT DISTINCT ON (producto_id) producto_id,
       sum(sobrante) OVER (PARTITION BY producto_id), costo_unitario, unidades_por_bulto, presentacion
FROM sobrantes_previos
ORDER BY producto_id, fecha DESC;

INSERT INTO movimientos_stock (producto_id, fecha, tipo, cantidad, saldo, compra_id, motivo, usuario_id)
SELECT producto_id, fecha, 'COMPRA', sobrante,
       sum(sobrante) OVER (PARTITION BY producto_id ORDER BY fecha, compra_id), compra_id,
       'Sobrante de la compra', usuario_id
FROM sobrantes_previos;

DROP TABLE sobrantes_previos;
