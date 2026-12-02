-- Proveedores que venden por unidad, no solo bulto cerrado (Baggio): la compra sugiere exactamente
-- lo que pidieron los clientes y el dueño puede subir a medio bulto o bulto entero.
ALTER TABLE proveedores ADD COLUMN vende_suelto BOOLEAN NOT NULL DEFAULT false;

-- Lo comprado = bultos x unidades por bulto + unidades sueltas.
ALTER TABLE items_compra ADD COLUMN unidades_sueltas INTEGER NOT NULL DEFAULT 0;
ALTER TABLE items_compra ADD CONSTRAINT chk_items_compra_sueltas CHECK (unidades_sueltas >= 0);
