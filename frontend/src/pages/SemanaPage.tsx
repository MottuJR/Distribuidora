import { useEffect, useMemo, useState } from 'react';
import { Button, Card, Flex, Input, Select, Table, Tag, Tooltip, Typography, message } from 'antd';
import { SearchOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { AppLayout } from '../layout/AppLayout';
import { catalogoDeLaSemana } from '../api/listas';
import { mensajeDeError } from '../api/client';
import { ETIQUETA_ORIGEN_MARGEN, type ItemLista } from '../types';
import { useAuth } from '../auth/AuthContext';
import { formatearPesos, normalizar } from '../utils/formato';
import { ItemMovil } from '../components/ItemMovil';
import { useEsCelular } from '../hooks/useEsCelular';

/** Lo que se puede ofrecer esta semana: todas las listas vigentes juntas. */
export function SemanaPage() {
  const { hasRole } = useAuth();
  const veCostos = hasRole('DUENO', 'DEPOSITO');
  const [items, setItems] = useState<ItemLista[]>([]);
  const [cargando, setCargando] = useState(true);
  const [busqueda, setBusqueda] = useState('');
  const [proveedor, setProveedor] = useState<string>();
  const [categoria, setCategoria] = useState<string>();
  const [rubro, setRubro] = useState<string>();
  const esCelular = useEsCelular();
  const [mostrar, setMostrar] = useState(50);

  useEffect(() => {
    catalogoDeLaSemana()
      .then(setItems)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la lista de la semana')))
      .finally(() => setCargando(false));
  }, []);

  const proveedores = useMemo(() => [...new Set(items.map((i) => i.proveedorNombre))].sort(), [items]);
  const rubros = useMemo(
    () => [...new Set(items.map((i) => i.rubro).filter((r): r is string => r != null))].sort(),
    [items],
  );
  const categorias = useMemo(
    () => [...new Set(items.map((i) => i.categoriaNombre).filter((c): c is string => c != null))].sort(),
    [items],
  );

  const filtrados = useMemo(() => {
    const texto = normalizar(busqueda.trim());
    return items.filter(
      (i) =>
        (!proveedor || i.proveedorNombre === proveedor) &&
        (!categoria || i.categoriaNombre === categoria) &&
        (!rubro || i.rubro === rubro) &&
        (!texto || normalizar(i.nombre).includes(texto) || i.codigoBarras.includes(texto)),
    );
  }, [items, busqueda, proveedor, categoria, rubro]);

  const columnas: ColumnsType<ItemLista> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
    },
    { title: 'Presentación', dataIndex: 'presentacion', render: (v) => v ?? '—' },
    { title: 'Proveedor', dataIndex: 'proveedorNombre' },
    { title: 'Categoría', dataIndex: 'categoriaNombre', render: (v) => v ?? '—' },
    { title: 'U. x bulto', dataIndex: 'unidadesPorBulto', align: 'right', width: 90 },
    {
      title: 'Precio unidad',
      dataIndex: 'precioUnitario',
      align: 'right',
      render: (p: number) => <b>{formatearPesos(p)}</b>,
    },
    { title: 'Precio bulto', dataIndex: 'precioBulto', align: 'right', render: formatearPesos },
  ];

  // Costos y márgenes: solo dueño y depósito (al vendedor el backend no se los manda).
  if (veCostos) {
    columnas.push(
      {
        title: 'Margen',
        dataIndex: 'margenPorcentaje',
        align: 'right',
        render: (m: number, i) => (
          <Tooltip title={i.origenMargen ? `Margen ${ETIQUETA_ORIGEN_MARGEN[i.origenMargen]}` : undefined}>
            {m}% <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              {i.origenMargen ? ETIQUETA_ORIGEN_MARGEN[i.origenMargen] : ''}
            </Typography.Text>
          </Tooltip>
        ),
      },
      {
        title: 'Costo unidad',
        dataIndex: 'costoUnitario',
        align: 'right',
        render: (c: number, i) => (
          <Flex vertical align="end">
            {formatearPesos(c)}
            {i.proveedoresConMismoCodigo > 1 &&
              i.mejorCostoUnitario != null &&
              (c <= i.mejorCostoUnitario ? (
                <Tag color="green" style={{ marginInlineEnd: 0 }}>Más barato</Tag>
              ) : (
                <Tooltip title={`Otro proveedor lo tiene a ${formatearPesos(i.mejorCostoUnitario)}`}>
                  <Tag color="orange" style={{ marginInlineEnd: 0 }}>Hay más barato</Tag>
                </Tooltip>
              ))}
          </Flex>
        ),
      },
      { title: 'Costo bulto', dataIndex: 'costoBulto', align: 'right', render: formatearPesos },
    );
  }

  return (
    <AppLayout>
      <Card
        title="Lista de la semana"
        extra={<Typography.Text type="secondary">{filtrados.length} productos</Typography.Text>}
      >
        <Flex gap={12} wrap style={{ marginBottom: 16 }}>
          <Input allowClear autoFocus={!esCelular} prefix={<SearchOutlined />} placeholder="Buscar por nombre o código" style={{ width: esCelular ? '100%' : 280 }}
            value={busqueda} onChange={(e) => { setBusqueda(e.target.value); setMostrar(50); }} />
          <Select allowClear placeholder="Proveedor" style={{ width: 200 }} value={proveedor} onChange={setProveedor}
            options={proveedores.map((p) => ({ value: p, label: p }))} />
          <Select allowClear placeholder="Rubro" style={{ width: 160 }} value={rubro} onChange={setRubro}
            options={rubros.map((r) => ({ value: r, label: r }))} />
          <Select allowClear placeholder="Categoría" style={{ width: 200 }} value={categoria} onChange={setCategoria}
            options={categorias.map((c) => ({ value: c, label: c }))} />
        </Flex>
        {esCelular ? (
          <>
            {filtrados.slice(0, mostrar).map((i) => (
              <ItemMovil key={i.itemId} titulo={i.nombre}
                detalle={<>{[i.presentacion, i.proveedorNombre, `bulto x ${i.unidadesPorBulto}`].filter(Boolean).join(' · ')}
                  {veCostos && <><br />costo {formatearPesos(i.costoUnitario ?? 0)} · margen {i.margenPorcentaje}%</>}</>}
                accion={<Flex vertical align="end">
                  <Typography.Text strong>{formatearPesos(i.precioUnitario)}</Typography.Text>
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>bulto {formatearPesos(i.precioBulto)}</Typography.Text>
                </Flex>} />
            ))}
            {filtrados.length > mostrar && (
              <Button block style={{ marginTop: 12 }} onClick={() => setMostrar((m) => m + 50)}>
                Mostrar más ({filtrados.length - mostrar} restantes)
              </Button>
            )}
          </>
        ) : (
        <Table size="small" columns={columnas} dataSource={filtrados} rowKey="itemId" loading={cargando}
          pagination={{ pageSize: 50, showSizeChanger: true, pageSizeOptions: [50, 100, 200] }}
          locale={{ emptyText: 'No hay listas vigentes. Cargá la lista de cada proveedor en "Listas".' }} />
        )}
      </Card>
    </AppLayout>
  );
}
