-- El dueño pidió no tener en cuenta la columna "Stock CD" del mayorista: a veces marca "No"
-- productos que sí tienen. Se ofrece siempre toda la lista de la semana.
ALTER TABLE productos DROP COLUMN stock_proveedor;
ALTER TABLE items_lista DROP COLUMN stock_proveedor;
