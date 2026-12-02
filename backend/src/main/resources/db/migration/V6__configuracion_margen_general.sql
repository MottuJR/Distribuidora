-- Parámetros generales del negocio (una sola fila).
CREATE TABLE configuracion (
    id              SMALLINT     PRIMARY KEY DEFAULT 1,
    margen_general  NUMERIC(6, 2) NOT NULL DEFAULT 0,
    updated_at      TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT chk_configuracion_unica CHECK (id = 1),
    CONSTRAINT chk_configuracion_margen CHECK (margen_general >= 0)
);

INSERT INTO configuracion (id, margen_general) VALUES (1, 0);
