-- Cuentas donde los clientes transfieren (de la distribuidora o de conocidos).
CREATE TABLE cuentas_destino (
    id          BIGSERIAL PRIMARY KEY,
    nombre      VARCHAR(100) NOT NULL UNIQUE,
    titular     VARCHAR(150),
    alias_cbu   VARCHAR(100),
    activa      BOOLEAN      NOT NULL DEFAULT true,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP    NOT NULL DEFAULT now()
);

-- Cobro a un cliente (opcionalmente atado a un pedido). Nunca se borra: se anula.
CREATE TABLE cobros (
    id               BIGSERIAL PRIMARY KEY,
    cliente_id       BIGINT         NOT NULL REFERENCES clientes (id),
    pedido_id        BIGINT         REFERENCES pedidos (id),
    usuario_id       BIGINT         NOT NULL REFERENCES usuarios (id),
    fecha            TIMESTAMP      NOT NULL DEFAULT now(),
    total            NUMERIC(14, 2) NOT NULL,
    observaciones    VARCHAR(500),
    anulado          BOOLEAN        NOT NULL DEFAULT false,
    motivo_anulacion VARCHAR(300),
    fecha_anulacion  TIMESTAMP,
    anulado_por_id   BIGINT         REFERENCES usuarios (id),
    CONSTRAINT chk_cobros_total CHECK (total > 0)
);

CREATE INDEX idx_cobros_cliente ON cobros (cliente_id);
CREATE INDEX idx_cobros_fecha ON cobros (fecha);

CREATE TABLE comprobantes (
    id            BIGSERIAL PRIMARY KEY,
    nombre        VARCHAR(255) NOT NULL,
    content_type  VARCHAR(100) NOT NULL,
    tamanio       INTEGER      NOT NULL,
    datos         BYTEA        NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT now()
);

-- Cómo se pagó: efectivo y/o una o más transferencias (cada una a una cuenta, con comprobante).
CREATE TABLE medios_cobro (
    id                BIGSERIAL PRIMARY KEY,
    cobro_id          BIGINT         NOT NULL REFERENCES cobros (id) ON DELETE CASCADE,
    tipo              VARCHAR(20)    NOT NULL,
    monto             NUMERIC(14, 2) NOT NULL,
    cuenta_destino_id BIGINT         REFERENCES cuentas_destino (id),
    comprobante_id    BIGINT         REFERENCES comprobantes (id),
    CONSTRAINT chk_medios_tipo CHECK (tipo IN ('EFECTIVO', 'TRANSFERENCIA')),
    CONSTRAINT chk_medios_monto CHECK (monto > 0),
    CONSTRAINT chk_medios_cuenta CHECK (tipo <> 'TRANSFERENCIA' OR cuenta_destino_id IS NOT NULL)
);

CREATE INDEX idx_medios_cobro_cuenta ON medios_cobro (cuenta_destino_id);
