-- El margen especial de un cliente también puede ser por categoría (ej. EMACOR: Sodas 3%), de cualquier proveedor.
-- Cada fila es de un proveedor o de una categoría, nunca las dos. La categoría gana sobre el proveedor.
ALTER TABLE margenes_cliente ALTER COLUMN proveedor_id DROP NOT NULL;
ALTER TABLE margenes_cliente ADD COLUMN categoria_id BIGINT REFERENCES categorias(id) ON DELETE CASCADE;
ALTER TABLE margenes_cliente ADD CONSTRAINT chk_margenes_cliente_proveedor_o_categoria
    CHECK ((proveedor_id IS NULL) <> (categoria_id IS NULL));
CREATE UNIQUE INDEX ux_margenes_cliente_categoria ON margenes_cliente (cliente_id, categoria_id) WHERE categoria_id IS NOT NULL;
