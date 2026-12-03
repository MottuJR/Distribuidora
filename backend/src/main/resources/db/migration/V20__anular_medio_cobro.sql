-- Se puede anular una parte de un cobro (el efectivo o una transferencia) y no el cobro entero.
-- cobros.total pasa a ser lo vigente; cada parte anulada guarda su motivo, cuándo y quién.
ALTER TABLE medios_cobro
    ADD COLUMN anulado          BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN motivo_anulacion VARCHAR(300),
    ADD COLUMN fecha_anulacion  TIMESTAMP,
    ADD COLUMN anulado_por_id   BIGINT REFERENCES usuarios (id);

-- Los cobros ya anulados: todas sus partes quedan anuladas con el mismo motivo.
UPDATE medios_cobro m
SET anulado = TRUE, motivo_anulacion = c.motivo_anulacion, fecha_anulacion = c.fecha_anulacion, anulado_por_id = c.anulado_por_id
FROM cobros c
WHERE c.id = m.cobro_id AND c.anulado;
