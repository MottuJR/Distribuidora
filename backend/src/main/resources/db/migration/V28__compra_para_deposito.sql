-- Compra para el depósito: productos cargados a mano (no vienen en la lista de la semana).
-- Cada compra así tiene su propia "lista" con estado DEPOSITO, que no se ofrece a los clientes.
ALTER TABLE listas_proveedor DROP CONSTRAINT chk_listas_estado;
ALTER TABLE listas_proveedor ADD CONSTRAINT chk_listas_estado CHECK (estado IN ('VIGENTE', 'RETIRADA', 'DEPOSITO'));
