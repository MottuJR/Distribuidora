import { useEffect, useMemo, useState } from 'react';
import {
  Alert, Button, Card, Empty, Flex, Input, InputNumber, Select, Space, Spin, Table, Tag, Typography, message,
} from 'antd';
import { DeleteOutlined, FileTextOutlined, PlusOutlined, SearchOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { useNavigate, useParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { catalogoDeLaSemana } from '../api/listas';
import { listarClientes } from '../api/clientes';
import { actualizarPedido, crearPedido, obtenerPedido } from '../api/pedidos';
import { mensajeDeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ESTADOS_PEDIDO, type Cliente, type ItemLista, type Pedido } from '../types';
import { formatearPesos, normalizar } from '../utils/formato';

interface Linea {
  itemListaId: number;
  descripcion: string;
  presentacion: string | null;
  proveedorNombre: string;
  unidadesPorBulto: number;
  precioUnitario: number;
  bultos: number;
  unidades: number;
  sinStock: boolean;
}

const MAX_RESULTADOS = 20;

export function PedidoFormPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { hasRole } = useAuth();
  const pedidoId = id && id !== 'nuevo' ? Number(id) : null;

  const [cargando, setCargando] = useState(true);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [semana, setSemana] = useState<ItemLista[]>([]);
  const [clientes, setClientes] = useState<Cliente[]>([]);
  const [clienteId, setClienteId] = useState<number>();
  const [observaciones, setObservaciones] = useState('');
  const [lineas, setLineas] = useState<Linea[]>([]);
  const [busqueda, setBusqueda] = useState('');
  const [guardando, setGuardando] = useState(false);

  const editable = hasRole('DUENO', 'VENDEDOR') && (!pedido || pedido.estado === 'PENDIENTE');

  useEffect(() => {
    Promise.all([catalogoDeLaSemana(), listarClientes(), pedidoId ? obtenerPedido(pedidoId) : Promise.resolve(null)])
      .then(([items, cs, p]) => {
        setSemana(items);
        setClientes(cs);
        if (p) {
          setPedido(p);
          setClienteId(p.clienteId);
          setObservaciones(p.observaciones ?? '');
          setLineas(p.items.map((i) => ({
            itemListaId: i.itemListaId,
            descripcion: i.descripcion,
            presentacion: i.presentacion,
            proveedorNombre: i.proveedorNombre,
            unidadesPorBulto: i.unidadesPorBulto,
            precioUnitario: i.precioUnitario, // el precio con el que se tomó
            bultos: i.bultos,
            unidades: i.unidades,
            sinStock: false,
          })));
        }
      })
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar el pedido')))
      .finally(() => setCargando(false));
  }, [pedidoId]);

  const resultados = useMemo(() => {
    const texto = normalizar(busqueda.trim());
    if (texto.length < 2) return [];
    const palabras = texto.split(/\s+/);
    return semana
      .filter((i) => {
        const nombre = normalizar(i.nombre + ' ' + (i.presentacion ?? ''));
        return i.codigoBarras.includes(texto) || palabras.every((p) => nombre.includes(p));
      })
      .slice(0, MAX_RESULTADOS);
  }, [semana, busqueda]);

  const enPedido = new Set(lineas.map((l) => l.itemListaId));

  function agregar(item: ItemLista) {
    setLineas((ls) => [...ls, {
      itemListaId: item.itemId,
      descripcion: item.nombre,
      presentacion: item.presentacion,
      proveedorNombre: item.proveedorNombre,
      unidadesPorBulto: item.unidadesPorBulto,
      precioUnitario: item.precioUnitario,
      bultos: 0,
      unidades: 0,
      sinStock: !item.stockProveedor,
    }]);
  }

  function cambiar(itemListaId: number, campo: 'bultos' | 'unidades', valor: number | null) {
    setLineas((ls) => ls.map((l) => (l.itemListaId === itemListaId ? { ...l, [campo]: valor ?? 0 } : l)));
  }

  const cantidad = (l: Linea) => l.bultos * l.unidadesPorBulto + l.unidades;
  const total = lineas.reduce((s, l) => s + cantidad(l) * l.precioUnitario, 0);
  const lineasVacias = lineas.filter((l) => cantidad(l) === 0).length;

  async function guardar() {
    if (!clienteId) {
      message.warning('Elegí el cliente');
      return;
    }
    if (lineas.length === 0 || lineasVacias > 0) {
      message.warning(lineas.length === 0 ? 'Agregá productos al pedido' : 'Hay productos sin cantidad');
      return;
    }
    setGuardando(true);
    const payload = {
      clienteId,
      observaciones: observaciones.trim() || null,
      items: lineas.map((l) => ({ itemListaId: l.itemListaId, bultos: l.bultos, unidades: l.unidades })),
    };
    try {
      const guardado = pedidoId ? await actualizarPedido(pedidoId, payload) : await crearPedido(payload);
      message.success(`Pedido N° ${guardado.id} guardado por ${formatearPesos(guardado.total)}`);
      navigate('/pedidos');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el pedido'));
    } finally {
      setGuardando(false);
    }
  }

  const columnasResultados: ColumnsType<ItemLista> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (n: string, i) => (
        <>
          {n} {!i.stockProveedor && <Tag color="red">Sin stock en el proveedor</Tag>}
        </>
      ),
    },
    { title: 'Presentación', dataIndex: 'presentacion', render: (v) => v ?? '—' },
    { title: 'Proveedor', dataIndex: 'proveedorNombre' },
    { title: 'U. x bulto', dataIndex: 'unidadesPorBulto', align: 'right' },
    { title: 'Precio unidad', dataIndex: 'precioUnitario', align: 'right', render: formatearPesos },
    { title: 'Precio bulto', dataIndex: 'precioBulto', align: 'right', render: formatearPesos },
    {
      width: 110,
      render: (_, i) =>
        enPedido.has(i.itemId) ? (
          <Typography.Text type="secondary">Agregado</Typography.Text>
        ) : (
          <Button size="small" icon={<PlusOutlined />} onClick={() => agregar(i)}>Agregar</Button>
        ),
    },
  ];

  const columnasLineas: ColumnsType<Linea> = [
    {
      title: 'Producto',
      dataIndex: 'descripcion',
      render: (d: string, l) => (
        <>
          <div>{d} {l.sinStock && <Tag color="red">Sin stock en el proveedor</Tag>}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[l.presentacion, l.proveedorNombre, `bulto x ${l.unidadesPorBulto}`].filter(Boolean).join(' · ')}
          </Typography.Text>
        </>
      ),
    },
    {
      title: 'Bultos',
      width: 100,
      render: (_, l) => (
        <InputNumber min={0} precision={0} value={l.bultos} disabled={!editable} style={{ width: 80 }}
          onChange={(v) => cambiar(l.itemListaId, 'bultos', v)} />
      ),
    },
    {
      title: 'Unidades',
      width: 100,
      render: (_, l) => (
        <InputNumber min={0} precision={0} value={l.unidades} disabled={!editable} style={{ width: 80 }}
          onChange={(v) => cambiar(l.itemListaId, 'unidades', v)} />
      ),
    },
    {
      title: 'Total u.',
      align: 'right',
      width: 80,
      render: (_, l) => (cantidad(l) === 0 ? <Typography.Text type="danger">0</Typography.Text> : cantidad(l)),
    },
    { title: 'Precio unidad', dataIndex: 'precioUnitario', align: 'right', render: formatearPesos },
    { title: 'Subtotal', align: 'right', render: (_, l) => formatearPesos(cantidad(l) * l.precioUnitario) },
    {
      width: 50,
      render: (_, l) =>
        editable && (
          <Button type="text" danger icon={<DeleteOutlined />}
            onClick={() => setLineas((ls) => ls.filter((x) => x.itemListaId !== l.itemListaId))} />
        ),
    },
  ];

  if (cargando) {
    return <AppLayout><Spin /></AppLayout>;
  }

  return (
    <AppLayout>
      <Flex vertical gap={16}>
        <Card
          title={pedido ? `Pedido N° ${pedido.id}` : 'Nuevo pedido'}
          extra={
            pedido && (
              <Space>
                <Tag color={ESTADOS_PEDIDO[pedido.estado].color}>{ESTADOS_PEDIDO[pedido.estado].label}</Tag>
                <Button icon={<FileTextOutlined />} onClick={() => window.open(`/pedidos/${pedido.id}/remito`, '_blank')}>
                  Remito
                </Button>
              </Space>
            )
          }
        >
          <Flex gap={12} wrap>
            <Select showSearch optionFilterProp="label" placeholder="Cliente" style={{ width: 320 }} value={clienteId}
              onChange={setClienteId} disabled={!editable}
              options={clientes.filter((c) => c.activo || c.id === clienteId).map((c) => ({
                value: c.id,
                label: [c.nombre, c.direccion].filter(Boolean).join(' — '),
              }))} />
            <Input placeholder="Observaciones (opcional)" style={{ flex: 1, minWidth: 240 }} value={observaciones}
              maxLength={500} disabled={!editable} onChange={(e) => setObservaciones(e.target.value)} />
          </Flex>
        </Card>

        {editable && (
          <Card size="small" title="Agregar productos de la lista de la semana">
            {semana.length === 0 ? (
              <Alert type="warning" showIcon title="No hay listas vigentes: cargá la lista de la semana primero." />
            ) : (
              <>
                <Input autoFocus allowClear size="large" prefix={<SearchOutlined />}
                  placeholder="Buscar por nombre, presentación o código (ej: yerba playadito 1kg)"
                  value={busqueda} onChange={(e) => setBusqueda(e.target.value)} style={{ marginBottom: 8 }} />
                {busqueda.trim().length >= 2 && (
                  <Table size="small" columns={columnasResultados} dataSource={resultados} rowKey="itemId"
                    pagination={false} locale={{ emptyText: 'Ningún producto de la lista coincide' }} />
                )}
              </>
            )}
          </Card>
        )}

        <Card
          title={`Productos del pedido (${lineas.length})`}
          extra={<Typography.Title level={4} style={{ margin: 0 }}>Total {formatearPesos(total)}</Typography.Title>}
        >
          {lineas.length === 0 ? (
            <Empty description="Buscá productos arriba y agregalos" />
          ) : (
            <Table size="small" columns={columnasLineas} dataSource={lineas} rowKey="itemListaId" pagination={false} />
          )}
          {editable && (
            <Flex justify="end" gap={8} style={{ marginTop: 16 }}>
              <Button onClick={() => navigate('/pedidos')}>Volver</Button>
              <Button type="primary" size="large" loading={guardando} onClick={guardar}>
                {pedidoId ? 'Guardar cambios' : 'Confirmar pedido'}
              </Button>
            </Flex>
          )}
        </Card>
      </Flex>
    </AppLayout>
  );
}
