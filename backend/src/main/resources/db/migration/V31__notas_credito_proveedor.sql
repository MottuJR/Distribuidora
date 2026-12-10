-- Lo que el proveedor cobró en el remito pero no mandó: el dueño lo marca en la recepción, producto por producto
-- (distinto de lo que no mandó ni cobró). Arma una nota de crédito a favor de la distribuidora, que el dueño
-- aplica en una compra siguiente al mismo proveedor (se resta de lo que hay que pagarle).
ALTER TABLE items_compra ADD COLUMN cobrado_sin_mandar INTEGER NOT NULL DEFAULT 0 CHECK (cobrado_sin_mandar >= 0);

CREATE TABLE notas_credito_proveedor (
    id                  BIGSERIAL      PRIMARY KEY,
    proveedor_id        BIGINT         NOT NULL REFERENCES proveedores (id),
    compra_id           BIGINT         NOT NULL UNIQUE REFERENCES compras (id) ON DELETE CASCADE,
    fecha               TIMESTAMP      NOT NULL DEFAULT now(),
    total               NUMERIC(14, 2) NOT NULL CHECK (total > 0),
    compra_aplicada_id  BIGINT         REFERENCES compras (id) ON DELETE SET NULL,
    aplicada_el         TIMESTAMP,
    CONSTRAINT chk_ncp_no_misma_compra CHECK (compra_aplicada_id IS NULL OR compra_aplicada_id <> compra_id)
);
CREATE INDEX idx_ncp_proveedor ON notas_credito_proveedor (proveedor_id);
CREATE INDEX idx_ncp_aplicada ON notas_credito_proveedor (compra_aplicada_id);

CREATE TABLE items_nota_credito_proveedor (
    id               BIGSERIAL      PRIMARY KEY,
    nota_id          BIGINT         NOT NULL REFERENCES notas_credito_proveedor (id) ON DELETE CASCADE,
    producto_id      BIGINT         NOT NULL REFERENCES productos (id),
    descripcion      VARCHAR(200)   NOT NULL,
    presentacion     VARCHAR(60),
    unidades         INTEGER        NOT NULL CHECK (unidades > 0),
    precio_unitario  NUMERIC(14, 4) NOT NULL,
    subtotal         NUMERIC(14, 2) NOT NULL
);
CREATE INDEX idx_items_ncp_nota ON items_nota_credito_proveedor (nota_id);
