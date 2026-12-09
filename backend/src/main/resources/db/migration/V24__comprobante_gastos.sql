-- Comprobante (imagen o PDF) de los gastos y sueldos pagados por transferencia.
ALTER TABLE gastos ADD COLUMN comprobante_id BIGINT REFERENCES comprobantes (id);
