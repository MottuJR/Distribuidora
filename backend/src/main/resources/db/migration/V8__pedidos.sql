CREATE TABLE pedidos (
    id              BIGSERIAL PRIMARY KEY,
    cliente_id      BIGINT         NOT NULL REFERENCES clientes (id),
    vendedor_id     BIGINT         NOT NULL REFERENCES usuarios (id),
    estado          VARCHAR(20)    NOT NULL,
    fecha           TIMESTAMP      NOT NULL DEFAULT now(),
    fecha_entrega   TIMESTAMP,
    observaciones   VARCHAR(500),
    total           NUMERIC(14, 2) NOT NULL,
    created_at      TIMESTAMP      NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_pedidos_estado CHECK (estado IN ('PENDIENTE', 'ENTREGADO', 'CANCELADO')),
    CONSTRAINT chk_pedidos_total CHECK (total >= 0)
);

CREATE INDEX idx_pedidos_cliente ON pedidos (cliente_id);
CREATE INDEX idx_pedidos_vendedor ON pedidos (vendedor_id);
CREATE INDEX idx_pedidos_fecha ON pedidos (fecha);

-- Cada línea apunta al ítem de la lista semanal con la que se tomó y congela precio y costo.
-- Cantidad pedida = bultos * unidades_por_bulto + unidades sueltas (siempre unidades enteras).
CREATE TABLE items_pedido (
    id                  BIGSERIAL PRIMARY KEY,
    pedido_id           BIGINT         NOT NULL REFERENCES pedidos (id) ON DELETE CASCADE,
    item_lista_id       BIGINT         NOT NULL REFERENCES items_lista (id),
    producto_id         BIGINT         NOT NULL REFERENCES productos (id),
    descripcion         VARCHAR(200)   NOT NULL,
    presentacion        VARCHAR(60),
    unidades_por_bulto  INTEGER        NOT NULL,
    bultos              INTEGER        NOT NULL,
    unidades            INTEGER        NOT NULL,
    cantidad_total      INTEGER        NOT NULL,
    precio_unitario     NUMERIC(14, 2) NOT NULL,
    costo_unitario      NUMERIC(14, 4) NOT NULL,
    subtotal            NUMERIC(14, 2) NOT NULL,
    CONSTRAINT uq_items_pedido_item UNIQUE (pedido_id, item_lista_id),
    CONSTRAINT chk_items_pedido_cantidades CHECK (bultos >= 0 AND unidades >= 0 AND cantidad_total > 0)
);

CREATE INDEX idx_items_pedido_producto ON items_pedido (producto_id);
