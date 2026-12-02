-- Gastos del negocio (combustible, sueldos, alquiler, servicios...). Se restan de la ganancia en Reportes.
CREATE TABLE categorias_gasto (
    id      BIGSERIAL    PRIMARY KEY,
    nombre  VARCHAR(100) NOT NULL UNIQUE,
    activa  BOOLEAN      NOT NULL DEFAULT true
);

INSERT INTO categorias_gasto (nombre) VALUES
    ('Combustible'), ('Sueldos y adelantos'), ('Alquiler'), ('Servicios (luz, agua, internet, teléfono)'),
    ('Vehículo y mantenimiento'), ('Impuestos y tasas'), ('Insumos (bolsas, cinta, etc.)'), ('Comida y viáticos'),
    ('Otros');

-- fecha es el día del gasto (sin hora). Un gasto no se borra: se anula con motivo.
CREATE TABLE gastos (
    id                BIGSERIAL      PRIMARY KEY,
    fecha             DATE           NOT NULL,
    categoria_id      BIGINT         NOT NULL REFERENCES categorias_gasto (id),
    descripcion       VARCHAR(300)   NOT NULL,
    monto             NUMERIC(14, 2) NOT NULL,
    medio             VARCHAR(20)    NOT NULL,
    cuenta_id         BIGINT         REFERENCES cuentas_destino (id),
    usuario_id        BIGINT         NOT NULL REFERENCES usuarios (id),
    anulado           BOOLEAN        NOT NULL DEFAULT false,
    motivo_anulacion  VARCHAR(300),
    created_at        TIMESTAMP      NOT NULL DEFAULT now(),
    updated_at        TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_gastos_monto CHECK (monto > 0),
    CONSTRAINT chk_gastos_medio CHECK (medio IN ('EFECTIVO', 'TRANSFERENCIA', 'OTRO'))
);

CREATE INDEX idx_gastos_fecha ON gastos (fecha);
