-- Margen propio de un proveedor: reemplaza al general para sus productos (la categoría y el producto lo pisan).
ALTER TABLE proveedores ADD COLUMN margen_porcentaje NUMERIC(6, 2) CHECK (margen_porcentaje >= 0);
