-- Recepción de la mercadería: se compara lo que llegó (remito del mayorista, en PDF o a mano) con lo
-- que se compró. El dueño decide a qué pedidos sacarles lo que no vino y qué hacer con lo que vino
-- de más. El stock del depósito ahora entra al recibir (antes entraba al confirmar la compra).

ALTER TABLE compras DROP CONSTRAINT chk_compras_estado;
ALTER TABLE compras ADD CONSTRAINT chk_compras_estado CHECK (estado IN ('BORRADOR', 'CONFIRMADA', 'RECIBIDA'));
ALTER TABLE compras ADD COLUMN fecha_recibida TIMESTAMP;
ALTER TABLE compras ADD COLUMN remito_numero VARCHAR(50);
ALTER TABLE compras ADD COLUMN remito_total NUMERIC(14, 2);

-- Las compras confirmadas antes de esto ya mandaron el sobrante al depósito: se dan por recibidas.
UPDATE compras SET estado = 'RECIBIDA', fecha_recibida = fecha_confirmada WHERE estado = 'CONFIRMADA';

-- El PDF del remito, para volver a verlo.
CREATE TABLE remitos_compra (
    compra_id     BIGINT       PRIMARY KEY REFERENCES compras (id) ON DELETE CASCADE,
    nombre        VARCHAR(255),
    datos         BYTEA        NOT NULL
);

-- Por producto: cuántas unidades llegaron, a qué precio (el del remito) y, si vino de más,
-- si queda en el depósito o se devuelve. Un producto que no se compró y vino igual se agrega con bultos = 0.
ALTER TABLE items_compra ADD COLUMN unidades_recibidas INTEGER;
ALTER TABLE items_compra ADD COLUMN costo_remito NUMERIC(14, 4);
ALTER TABLE items_compra ADD COLUMN destino_extra VARCHAR(20);
ALTER TABLE items_compra ADD CONSTRAINT chk_items_compra_recibidos CHECK (unidades_recibidas IS NULL OR unidades_recibidas >= 0);
ALTER TABLE items_compra ADD CONSTRAINT chk_items_compra_destino CHECK (destino_extra IS NULL OR destino_extra IN ('STOCK', 'DEVUELTO'));

-- Renglones del remito que no están en la lista del proveedor (no se pueden vender ni guardar).
CREATE TABLE remito_sin_producto (
    id                  BIGSERIAL      PRIMARY KEY,
    compra_id           BIGINT         NOT NULL REFERENCES compras (id) ON DELETE CASCADE,
    codigos             VARCHAR(200)   NOT NULL,
    descripcion         VARCHAR(300)   NOT NULL,
    unidades_por_bulto  INTEGER        NOT NULL,
    bultos              INTEGER        NOT NULL,
    precio_unitario     NUMERIC(14, 4) NOT NULL
);

-- Lo que se le sacó a un pedido porque el mayorista no lo entregó. Queda para el remito del cliente
-- ("no vino") y para poder devolverlo si fue un error.
CREATE TABLE faltantes_pedido (
    id               BIGSERIAL      PRIMARY KEY,
    pedido_id        BIGINT         NOT NULL REFERENCES pedidos (id) ON DELETE CASCADE,
    item_lista_id    BIGINT         NOT NULL REFERENCES items_lista (id),
    compra_id        BIGINT         REFERENCES compras (id),
    descripcion      VARCHAR(200)   NOT NULL,
    presentacion     VARCHAR(60),
    unidades         INTEGER        NOT NULL,
    precio_unitario  NUMERIC(14, 2) NOT NULL,
    costo_unitario   NUMERIC(14, 4) NOT NULL,
    usuario_id       BIGINT         REFERENCES usuarios (id),
    fecha            TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_faltantes_unidades CHECK (unidades > 0)
);

CREATE INDEX idx_faltantes_pedido ON faltantes_pedido (pedido_id);
CREATE INDEX idx_faltantes_compra ON faltantes_pedido (compra_id);
