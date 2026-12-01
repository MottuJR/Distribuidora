CREATE TABLE proveedores (
    id         BIGSERIAL PRIMARY KEY,
    nombre     VARCHAR(150) NOT NULL UNIQUE,
    contacto   VARCHAR(150),
    telefono   VARCHAR(30),
    email      VARCHAR(160),
    activo     BOOLEAN      NOT NULL DEFAULT true,
    created_at TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE categorias (
    id                 BIGSERIAL PRIMARY KEY,
    nombre             VARCHAR(100) NOT NULL UNIQUE,
    margen_porcentaje  NUMERIC(6, 2),
    activo             BOOLEAN      NOT NULL DEFAULT true,
    created_at         TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT chk_categorias_margen CHECK (margen_porcentaje IS NULL OR margen_porcentaje >= 0)
);

-- Catálogo histórico: un producto por (proveedor, código de barras). El mismo código en dos
-- proveedores son dos productos distintos (se agrupan por código para comparar precios).
CREATE TABLE productos (
    id                  BIGSERIAL PRIMARY KEY,
    proveedor_id        BIGINT        NOT NULL REFERENCES proveedores (id),
    codigo_barras       VARCHAR(30)   NOT NULL,
    nombre              VARCHAR(200)  NOT NULL,
    nombre_proveedor    VARCHAR(200)  NOT NULL,
    presentacion        VARCHAR(60),
    unidades_por_bulto  INTEGER       NOT NULL,
    costo_unitario      NUMERIC(12, 2) NOT NULL,
    categoria_id        BIGINT        REFERENCES categorias (id),
    margen_porcentaje   NUMERIC(6, 2),
    estado_revision     VARCHAR(20)   NOT NULL DEFAULT 'A_REVISAR',
    activo              BOOLEAN       NOT NULL DEFAULT true,
    created_at          TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at          TIMESTAMP     NOT NULL DEFAULT now(),
    CONSTRAINT uq_productos_proveedor_codigo UNIQUE (proveedor_id, codigo_barras),
    CONSTRAINT chk_productos_unidades_bulto CHECK (unidades_por_bulto >= 1),
    CONSTRAINT chk_productos_costo CHECK (costo_unitario >= 0),
    CONSTRAINT chk_productos_margen CHECK (margen_porcentaje IS NULL OR margen_porcentaje >= 0),
    CONSTRAINT chk_productos_estado_revision CHECK (estado_revision IN ('A_REVISAR', 'REVISADO'))
);

CREATE INDEX idx_productos_codigo_barras ON productos (codigo_barras);
CREATE INDEX idx_productos_estado_revision ON productos (estado_revision);

CREATE TABLE listas_proveedor (
    id              BIGSERIAL PRIMARY KEY,
    proveedor_id    BIGINT       NOT NULL REFERENCES proveedores (id),
    nombre_archivo  VARCHAR(255),
    estado          VARCHAR(20)  NOT NULL,
    fecha_carga     TIMESTAMP    NOT NULL DEFAULT now(),
    fecha_retiro    TIMESTAMP,
    usuario_id      BIGINT       REFERENCES usuarios (id),
    CONSTRAINT chk_listas_estado CHECK (estado IN ('VIGENTE', 'RETIRADA'))
);

-- Como mucho una lista vigente por proveedor.
CREATE UNIQUE INDEX uq_listas_vigente_por_proveedor ON listas_proveedor (proveedor_id) WHERE estado = 'VIGENTE';

-- Foto de cada fila de la lista tal como vino: también funciona como historial de costos.
CREATE TABLE items_lista (
    id                  BIGSERIAL PRIMARY KEY,
    lista_id            BIGINT         NOT NULL REFERENCES listas_proveedor (id),
    producto_id         BIGINT         NOT NULL REFERENCES productos (id),
    descripcion         VARCHAR(200)   NOT NULL,
    presentacion        VARCHAR(60),
    unidades_por_bulto  INTEGER        NOT NULL,
    costo_unitario      NUMERIC(12, 2) NOT NULL,
    CONSTRAINT uq_items_lista_producto UNIQUE (lista_id, producto_id)
);

CREATE INDEX idx_items_lista_producto ON items_lista (producto_id);
