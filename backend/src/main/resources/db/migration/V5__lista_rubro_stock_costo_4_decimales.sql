-- La lista real del mayorista trae el precio con 4 decimales y viene separada en hojas
-- (ALMACEN, BEBIDAS, LIMP Y PERF) que tomamos como "rubro", más una columna "Stock CD" (Si/No).
ALTER TABLE productos ALTER COLUMN costo_unitario TYPE NUMERIC(14, 4);
ALTER TABLE productos ADD COLUMN rubro VARCHAR(60);
ALTER TABLE productos ADD COLUMN stock_proveedor BOOLEAN NOT NULL DEFAULT true;

ALTER TABLE items_lista ALTER COLUMN costo_unitario TYPE NUMERIC(14, 4);
ALTER TABLE items_lista ADD COLUMN rubro VARCHAR(60);
ALTER TABLE items_lista ADD COLUMN stock_proveedor BOOLEAN NOT NULL DEFAULT true;

CREATE INDEX idx_productos_rubro ON productos (rubro);
