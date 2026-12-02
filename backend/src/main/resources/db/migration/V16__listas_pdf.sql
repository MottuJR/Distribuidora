-- Listas en PDF (Baggio): sin código de barras (se usa el código interno del proveedor) ni
-- unidades por bulto, y el precio a veces es por unidad y a veces por caja. Se confirma una vez
-- por producto y se recuerda para las semanas siguientes.

-- null = no se sabe (listas en Excel, donde el costo ya viene por unidad); true = el precio de la lista es por caja.
ALTER TABLE productos ADD COLUMN precio_por_bulto BOOLEAN;

-- Precio tal como vino en el PDF (por unidad o por caja), si era por caja y si falta confirmarlo.
-- Mientras falta confirmar, el producto no se ofrece para la venta.
ALTER TABLE items_lista ADD COLUMN precio_lista NUMERIC(14, 4);
ALTER TABLE items_lista ADD COLUMN precio_por_bulto BOOLEAN;
ALTER TABLE items_lista ADD COLUMN a_confirmar BOOLEAN NOT NULL DEFAULT false;
