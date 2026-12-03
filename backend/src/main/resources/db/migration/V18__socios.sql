-- Socios de la distribuidora: personas que reciben transferencias de clientes en sus cuentas y/o le
-- prestan plata al negocio. Cada uno lleva un saldo: positivo = nos debe, negativo = le debemos.
-- Los dueños se marcan como tales y no llevan saldo (la plata en sus cuentas es del negocio).
CREATE TABLE socios (
    id          BIGSERIAL PRIMARY KEY,
    nombre      VARCHAR(100) NOT NULL UNIQUE,
    telefono    VARCHAR(50),
    notas       VARCHAR(500),
    es_dueno    BOOLEAN      NOT NULL DEFAULT false,
    activo      BOOLEAN      NOT NULL DEFAULT true,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP    NOT NULL DEFAULT now()
);

-- De quién es cada cuenta para transferencias (sin socio: de la distribuidora).
ALTER TABLE cuentas_destino ADD COLUMN socio_id BIGINT REFERENCES socios (id);
CREATE INDEX idx_cuentas_destino_socio ON cuentas_destino (socio_id);

-- Lo que se carga a mano. Los cobros por transferencia a sus cuentas y los gastos pagados desde
-- ellas se suman solos (no se guardan acá). Nunca se borra: se anula.
--   PRESTAMO          nos prestó plata           -> le debemos más
--   DEVOLUCION        le devolvimos plata         -> le debemos menos
--   ENTREGA_COBRADO   nos pasó lo cobrado         -> nos debe menos
--   PAGO_GASTO        pagó un gasto del negocio   -> le debemos más
CREATE TABLE movimientos_socio (
    id               BIGSERIAL      PRIMARY KEY,
    socio_id         BIGINT         NOT NULL REFERENCES socios (id),
    fecha            DATE           NOT NULL,
    tipo             VARCHAR(20)    NOT NULL,
    medio            VARCHAR(20)    NOT NULL,
    monto            NUMERIC(14, 2) NOT NULL,
    detalle          VARCHAR(300),
    usuario_id       BIGINT         NOT NULL REFERENCES usuarios (id),
    anulado          BOOLEAN        NOT NULL DEFAULT false,
    motivo_anulacion VARCHAR(300),
    created_at       TIMESTAMP      NOT NULL DEFAULT now(),
    updated_at       TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_mov_socio_tipo CHECK (tipo IN ('PRESTAMO', 'DEVOLUCION', 'ENTREGA_COBRADO', 'PAGO_GASTO')),
    CONSTRAINT chk_mov_socio_medio CHECK (medio IN ('EFECTIVO', 'TRANSFERENCIA')),
    CONSTRAINT chk_mov_socio_monto CHECK (monto > 0)
);

CREATE INDEX idx_movimientos_socio ON movimientos_socio (socio_id, fecha);
