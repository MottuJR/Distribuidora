-- Datos básicos del cliente: solo el nombre es obligatorio.
CREATE TABLE clientes (
    id          BIGSERIAL PRIMARY KEY,
    nombre      VARCHAR(150) NOT NULL,
    telefono    VARCHAR(40),
    direccion   VARCHAR(200),
    localidad   VARCHAR(100),
    cuit        VARCHAR(20),
    email       VARCHAR(160),
    notas       VARCHAR(500),
    activo      BOOLEAN      NOT NULL DEFAULT true,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE INDEX idx_clientes_nombre ON clientes (lower(nombre));
