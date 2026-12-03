-- Margen especial de un cliente para todo lo de un proveedor (ej. EMACOR: 2% en Mariano Max). Para ese
-- cliente reemplaza el margen del producto, de la categoría y el general.
CREATE TABLE margenes_cliente (
    id                BIGSERIAL PRIMARY KEY,
    cliente_id        BIGINT        NOT NULL REFERENCES clientes(id),
    proveedor_id      BIGINT        NOT NULL REFERENCES proveedores(id),
    margen_porcentaje NUMERIC(7, 2) NOT NULL CHECK (margen_porcentaje >= 0),
    UNIQUE (cliente_id, proveedor_id)
);
