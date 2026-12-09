-- El dueño puede cambiarle el precio a una línea de un pedido o hacerle un descuento en %, solo para ese pedido.
-- precio_lista: el que calculó el sistema (costo + margen) al tomarlo; precio_manual: el que puso el dueño (o null);
-- precio_unitario sigue siendo el que se cobra: (precio_manual o precio_lista) menos el descuento.
ALTER TABLE items_pedido ADD COLUMN precio_lista NUMERIC(14, 2);
UPDATE items_pedido SET precio_lista = precio_unitario;
ALTER TABLE items_pedido ALTER COLUMN precio_lista SET NOT NULL;
ALTER TABLE items_pedido ADD COLUMN precio_manual NUMERIC(14, 2) CHECK (precio_manual > 0);
ALTER TABLE items_pedido ADD COLUMN descuento_porcentaje NUMERIC(5, 2) NOT NULL DEFAULT 0
    CHECK (descuento_porcentaje >= 0 AND descuento_porcentaje < 100);
