-- Empleados: son los usuarios (menos clientes). Se registra lo que se les paga (sueldos y adelantos,
-- como gastos) y lo que sacan del depósito (consumos), que el dueño descuenta al pagar o bonifica.

-- Margen que se le cobra a cada empleado sobre el costo de lo que saca (por ahora 0: al costo).
ALTER TABLE usuarios ADD COLUMN margen_consumo NUMERIC(6, 2) NOT NULL DEFAULT 0;
ALTER TABLE usuarios ADD CONSTRAINT chk_usuarios_margen_consumo CHECK (margen_consumo >= 0);

-- Las categorías de sueldo piden a qué empleado se le pagó.
ALTER TABLE categorias_gasto ADD COLUMN es_sueldo BOOLEAN NOT NULL DEFAULT false;
UPDATE categorias_gasto SET es_sueldo = true WHERE nombre = 'Sueldos y adelantos';

ALTER TABLE gastos ADD COLUMN empleado_id BIGINT REFERENCES usuarios (id);
ALTER TABLE gastos ADD COLUMN tipo_pago VARCHAR(20);
-- Parte del pago que se cubrió con consumos descontados: en mano = monto - descuento_consumos.
ALTER TABLE gastos ADD COLUMN descuento_consumos NUMERIC(14, 2) NOT NULL DEFAULT 0;
ALTER TABLE gastos ADD CONSTRAINT chk_gastos_tipo_pago CHECK (tipo_pago IS NULL OR tipo_pago IN ('SUELDO', 'ADELANTO'));
ALTER TABLE gastos ADD CONSTRAINT chk_gastos_empleado CHECK ((empleado_id IS NULL) = (tipo_pago IS NULL));
CREATE INDEX idx_gastos_empleado ON gastos (empleado_id) WHERE empleado_id IS NOT NULL;

-- Lo que un empleado saca del depósito. El valor queda congelado (costo y margen de ese día).
-- PENDIENTE: lo debe. DESCONTADO: se le restó de un pago (gasto_id). BONIFICADO: se lo regalaron
-- (cuenta como gasto). ANULADO: fue un error y la mercadería volvió al depósito.
CREATE TABLE consumos_empleado (
    id               BIGSERIAL      PRIMARY KEY,
    empleado_id      BIGINT         NOT NULL REFERENCES usuarios (id),
    producto_id      BIGINT         NOT NULL REFERENCES productos (id),
    fecha            DATE           NOT NULL,
    cantidad         INTEGER        NOT NULL,
    costo_unitario   NUMERIC(14, 4) NOT NULL,
    margen           NUMERIC(6, 2)  NOT NULL,
    total            NUMERIC(14, 2) NOT NULL,
    total_costo      NUMERIC(14, 2) NOT NULL,
    estado           VARCHAR(20)    NOT NULL DEFAULT 'PENDIENTE',
    gasto_id         BIGINT         REFERENCES gastos (id),
    resuelto_el      DATE,
    motivo           VARCHAR(300),
    usuario_id       BIGINT         NOT NULL REFERENCES usuarios (id),
    resuelto_por_id  BIGINT         REFERENCES usuarios (id),
    created_at       TIMESTAMP      NOT NULL DEFAULT now(),
    updated_at       TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_consumos_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_consumos_estado CHECK (estado IN ('PENDIENTE', 'DESCONTADO', 'BONIFICADO', 'ANULADO')),
    CONSTRAINT chk_consumos_descontado CHECK ((estado = 'DESCONTADO') = (gasto_id IS NOT NULL))
);

CREATE INDEX idx_consumos_empleado ON consumos_empleado (empleado_id, fecha);

ALTER TABLE movimientos_stock DROP CONSTRAINT chk_movimientos_stock_tipo;
ALTER TABLE movimientos_stock ADD CONSTRAINT chk_movimientos_stock_tipo
    CHECK (tipo IN ('COMPRA', 'PEDIDO', 'AJUSTE', 'CONSUMO'));
ALTER TABLE movimientos_stock ADD COLUMN consumo_id BIGINT REFERENCES consumos_empleado (id);

-- Lo que cuenta como gasto en Reportes: los gastos no anulados y lo que se bonificó a empleados (al costo).
CREATE VIEW gastos_efectivos AS
SELECT g.fecha, cg.nombre AS categoria, g.monto
FROM gastos g JOIN categorias_gasto cg ON cg.id = g.categoria_id
WHERE NOT g.anulado
UNION ALL
SELECT c.resuelto_el, 'Consumos bonificados', c.total_costo
FROM consumos_empleado c
WHERE c.estado = 'BONIFICADO';
