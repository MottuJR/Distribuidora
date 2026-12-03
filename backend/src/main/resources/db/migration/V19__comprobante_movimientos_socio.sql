-- Comprobante (imagen o PDF) de los movimientos de socios por transferencia: préstamos, devoluciones, entregas.
ALTER TABLE movimientos_socio ADD COLUMN comprobante_id BIGINT REFERENCES comprobantes (id);
