-- Se guarda el Excel original de cada lista: la compra se le devuelve al mayorista en ese mismo
-- archivo, con la columna PEDIDO completa (en bultos).
CREATE TABLE archivos_lista (
    lista_id      BIGINT       PRIMARY KEY REFERENCES listas_proveedor (id),
    nombre        VARCHAR(255),
    content_type  VARCHAR(150),
    datos         BYTEA        NOT NULL
);

-- Cierre de la toma de pedidos de una lista (el martes a la tarde): ya no se agregan productos
-- de esa lista a los pedidos; lo ya pedido solo se puede bajar (faltantes).
ALTER TABLE listas_proveedor ADD COLUMN pedidos_cerrados BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE listas_proveedor ADD COLUMN fecha_cierre TIMESTAMP;

-- Compra al proveedor armada al cerrar los pedidos de su lista. Una por lista.
CREATE TABLE compras (
    id               BIGSERIAL PRIMARY KEY,
    proveedor_id     BIGINT      NOT NULL REFERENCES proveedores (id),
    lista_id         BIGINT      NOT NULL UNIQUE REFERENCES listas_proveedor (id),
    estado           VARCHAR(20) NOT NULL,
    fecha            TIMESTAMP   NOT NULL DEFAULT now(),
    usuario_id       BIGINT      REFERENCES usuarios (id),
    fecha_confirmada TIMESTAMP,
    CONSTRAINT chk_compras_estado CHECK (estado IN ('BORRADOR', 'CONFIRMADA'))
);

-- Bultos a comprar por producto (lo pedido por los clientes se calcula al vuelo desde los pedidos).
CREATE TABLE items_compra (
    id             BIGSERIAL PRIMARY KEY,
    compra_id      BIGINT  NOT NULL REFERENCES compras (id) ON DELETE CASCADE,
    item_lista_id  BIGINT  NOT NULL REFERENCES items_lista (id),
    bultos         INTEGER NOT NULL,
    CONSTRAINT uq_items_compra UNIQUE (compra_id, item_lista_id),
    CONSTRAINT chk_items_compra_bultos CHECK (bultos >= 0)
);
