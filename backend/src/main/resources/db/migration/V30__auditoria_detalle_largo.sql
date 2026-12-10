-- El detalle de la auditoría no tiene límite: un pedido con muchos precios especiales o descuentos pasaba de 500
-- caracteres y no se podía guardar ("la operación viola una restricción de los datos").
ALTER TABLE registro_auditoria ALTER COLUMN detalle TYPE TEXT;
