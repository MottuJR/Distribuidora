import { useEffect, useMemo, useState } from 'react';
import {
  Alert, Button, Card, Empty, Flex, Input, InputNumber, Select, Space, Spin, Table, Tag, Typography, message,
} from 'antd';
import { DeleteOutlined, FileTextOutlined, InboxOutlined, PlusOutlined, SearchOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { useNavigate, useParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { catalogoDeLaSemana } from '../api/listas';
import { listarClientes } from '../api/clientes';
import { actualizarPedido, bultosDeLaSemana, crearPedido, obtenerPedido } from '../api/pedidos';
import { stockDisponible } from '../api/stock';
import { BultosAbiertos } from '../components/BultosAbiertos';
import { aBultos } from '../utils/bultos';
import { mensajeDeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ESTADOS_PEDIDO, type BultoConsolidado, type Cliente, type ItemLista, type ItemStock, type Pedido } from '../types';
import { formatearPesos, normalizar } from '../utils/formato';

/** Una línea es de la lista de la semana (itemListaId) o del depósito propio (productoStockId). */
interface Linea {
  clave: string;
  itemListaId: number | null;
  productoStockId: number | null;
  descripcion: string;
  presentacion: string | null;
  proveedorNombre: string;
  unidadesPorBulto: number;
  precioUnitario: number;
  bultos: number;
  unidades: number;
}

const MAX_RESULTADOS = 20;

const claveLista = (itemListaId: number) => `L${itemListaId}`;
const claveStock = (productoId: number) => `S${productoId}`;

/** "En la semana: 13 u. = 1 bulto + 1 u. (faltan 11 para cerrar)" */
function NotaBulto({ b }: { b?: BultoConsolidado }) {
  if (!b) return null;
  const texto = `En la semana: ${b.unidadesPedidas} u. = ${b.bultosCompletos} ${b.bultosCompletos === 1 ? 'bulto' : 'bultos'}`;
  return (
    <div style={{ fontSize: 12 }}>
      {b.faltanParaCerrar === 0 ? (
        <Typography.Text type="success">{texto} {b.bultosCompletos === 1 ? 'justo' : 'justos'}</Typography.Text>
      ) : (
        <Typography.Text type="warning">
          {texto} + {b.unidadesSueltas} u. (faltan {b.faltanParaCerrar} para cerrar)
        </Typography.Text>
      )}
    </div>
  );
}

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

  // Lo pedido en la semana por todos los clientes (ya guardado), para los bultos abiertos.
  const [bultosGuardados, setBultosGuardados] = useState<BultoConsolidado[]>([]);
  // Lo que hay en el depósito propio (sin contar lo que este pedido ya se llevó).
  const [deposito, setDeposito] = useState<ItemStock[]>([]);
  const [busquedaStock, setBusquedaStock] = useState('');

  useEffect(() => {
    Promise.all([
      catalogoDeLaSemana(),
      listarClientes(),
      pedidoId ? obtenerPedido(pedidoId) : Promise.resolve(null),
      bultosDeLaSemana(),
      stockDisponible(),
    ])
      .then(([items, cs, p, bs, st]) => {
        setDeposito(st);
        setSemana(items);
        setClientes(cs);
        setBultosGuardados(bs);
        if (p) {
          setPedido(p);
          setClienteId(p.clienteId);
          setObservaciones(p.observaciones ?? '');
          setLineas(p.items.map((i) => ({
            clave: i.desdeStock ? claveStock(i.productoId) : claveLista(i.itemListaId!),
            itemListaId: i.itemListaId,
            productoStockId: i.desdeStock ? i.productoId : null,
            descripcion: i.descripcion,
            presentacion: i.presentacion,
            proveedorNombre: i.proveedorNombre,
            unidadesPorBulto: i.unidadesPorBulto,
            precioUnitario: i.precioUnitario, // el precio con el que se tomó
            bultos: i.bultos,
            unidades: i.unidades,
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

  const enPedido = new Set(lineas.map((l) => l.clave));

  const resultadosStock = useMemo(() => {
    const texto = normalizar(busquedaStock.trim());
    const palabras = texto.split(/\s+/);
    return deposito.filter((s) => {
      const nombre = normalizar(s.nombre + ' ' + (s.presentacion ?? '') + ' ' + s.proveedorNombre);
      return !texto || s.codigoBarras.includes(texto) || palabras.every((p) => nombre.includes(p));
    });
  }, [deposito, busquedaStock]);

  /** Hasta cuánto puede llevarse este pedido del depósito: lo que hay más lo que ya tenía guardado. */
  function maximoStock(productoId: number) {
    const hay = deposito.find((s) => s.productoId === productoId)?.cantidad ?? 0;
    const guardado = pedido && pedido.estado === 'PENDIENTE'
      ? pedido.items.find((i) => i.desdeStock && i.productoId === productoId)?.cantidadTotal ?? 0
      : 0;
    return hay + guardado;
  }

  function agregarStock(s: ItemStock) {
    setLineas((ls) => [...ls, {
      clave: claveStock(s.productoId),
      itemListaId: null,
      productoStockId: s.productoId,
      descripcion: s.nombre,
      presentacion: s.presentacion,
      proveedorNombre: s.proveedorNombre,
      unidadesPorBulto: s.unidadesPorBulto,
      precioUnitario: s.precioUnitario,
      bultos: 0,
      unidades: 0,
    }]);
  }

  function agregar(item: ItemLista) {
    setLineas((ls) => [...ls, {
      clave: claveLista(item.itemId),
      itemListaId: item.itemId,
      productoStockId: null,
      descripcion: item.nombre,
      presentacion: item.presentacion,
      proveedorNombre: item.proveedorNombre,
      unidadesPorBulto: item.unidadesPorBulto,
      precioUnitario: item.precioUnitario,
      bultos: 0,
      unidades: 0,
    }]);
  }

  function cambiar(clave: string, campo: 'bultos' | 'unidades', valor: number | null) {
    setLineas((ls) => ls.map((l) => (l.clave === clave ? { ...l, [campo]: valor ?? 0 } : l)));
  }

  const cantidad = (l: Linea) => l.bultos * l.unidadesPorBulto + l.unidades;
  const total = lineas.reduce((s, l) => s + cantidad(l) * l.precioUnitario, 0);
  const lineasVacias = lineas.filter((l) => cantidad(l) === 0).length;
  const excedidas = lineas.filter((l) => l.productoStockId != null && cantidad(l) > maximoStock(l.productoStockId));
  // Los bultos abiertos son solo de la lista semanal (lo del depósito no se le compra al proveedor).
  const lineasLista = lineas.filter((l): l is Linea & { itemListaId: number } => l.itemListaId != null);

  // Bultos de la semana contando lo que se está anotando ahora: a lo ya guardado se le resta lo que
  // este pedido tenía guardado (si se está editando) y se le suma lo que tiene en pantalla.
  const bultosConEstePedido = useMemo(() => {
    const guardadoEnEste = new Map<number, number>();
    if (pedido && pedido.estado !== 'CANCELADO') {
      for (const i of pedido.items) if (i.itemListaId != null) guardadoEnEste.set(i.itemListaId, i.cantidadTotal);
    }
    const porItem = new Map(bultosGuardados.map((b) => [b.itemListaId, { ...b }]));
    for (const l of lineasLista) {
      const anterior = guardadoEnEste.get(l.itemListaId) ?? 0;
      const base = porItem.get(l.itemListaId);
      if (base) {
        base.unidadesPedidas += cantidad(l) - anterior;
        if (anterior === 0 && cantidad(l) > 0) base.cantidadPedidos += 1;
      } else if (cantidad(l) > 0) {
        porItem.set(l.itemListaId, {
          itemListaId: l.itemListaId, productoId: 0, nombre: l.descripcion, presentacion: l.presentacion,
          proveedorNombre: l.proveedorNombre, unidadesPorBulto: l.unidadesPorBulto, unidadesPedidas: cantidad(l),
          bultosCompletos: 0, unidadesSueltas: 0, faltanParaCerrar: 0, cantidadPedidos: 1, pedidosCerrados: false,
        });
      }
    }
    // Líneas que se sacaron del pedido en pantalla: restar lo que tenían guardado.
    for (const [itemListaId, anterior] of guardadoEnEste) {
      const base = porItem.get(itemListaId);
      if (base && !lineasLista.some((l) => l.itemListaId === itemListaId)) {
        base.unidadesPedidas -= anterior;
        base.cantidadPedidos -= 1;
      }
    }
    return new Map([...porItem].filter(([, b]) => b.unidadesPedidas > 0).map(([k, b]) => [k, aBultos(b)]));
  }, [bultosGuardados, lineasLista, pedido]);

  /** Suma a este pedido las unidades que faltan para cerrar el bulto. */
  function completar(fila: BultoConsolidado) {
    const existente = lineas.find((l) => l.itemListaId === fila.itemListaId);
    if (existente) {
      cambiar(existente.clave, 'unidades', existente.unidades + fila.faltanParaCerrar);
    } else {
      const item = semana.find((i) => i.itemId === fila.itemListaId);
      if (!item) {
        message.warning('Ese producto ya no está en la lista de la semana');
        return;
      }
      setLineas((ls) => [...ls, {
        clave: claveLista(item.itemId),
        itemListaId: item.itemId,
        productoStockId: null,
        descripcion: item.nombre,
        presentacion: item.presentacion,
        proveedorNombre: item.proveedorNombre,
        unidadesPorBulto: item.unidadesPorBulto,
        precioUnitario: item.precioUnitario,
        bultos: 0,
        unidades: fila.faltanParaCerrar,
      }]);
    }
    message.success(`Agregadas ${fila.faltanParaCerrar} u. de ${fila.nombre}: bulto completo`);
  }

  async function guardar() {
    if (!clienteId) {
      message.warning('Elegí el cliente');
      return;
    }
    if (lineas.length === 0 || lineasVacias > 0) {
      message.warning(lineas.length === 0 ? 'Agregá productos al pedido' : 'Hay productos sin cantidad');
      return;
    }
    if (excedidas.length > 0) {
      message.warning(`Del depósito no alcanza: ${excedidas.map((l) => l.descripcion).join(', ')}`);
      return;
    }
    setGuardando(true);
    const payload = {
      clienteId,
      observaciones: observaciones.trim() || null,
      items: lineas.map((l) => ({
        itemListaId: l.itemListaId, productoStockId: l.productoStockId, bultos: l.bultos, unidades: l.unidades,
      })),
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
    },
    { title: 'Presentación', dataIndex: 'presentacion', render: (v) => v ?? '—' },
    { title: 'Proveedor', dataIndex: 'proveedorNombre' },
    { title: 'U. x bulto', dataIndex: 'unidadesPorBulto', align: 'right' },
    { title: 'Precio unidad', dataIndex: 'precioUnitario', align: 'right', render: formatearPesos },
    { title: 'Precio bulto', dataIndex: 'precioBulto', align: 'right', render: formatearPesos },
    {
      width: 110,
      render: (_, i) =>
        enPedido.has(claveLista(i.itemId)) ? (
          <Typography.Text type="secondary">Agregado</Typography.Text>
        ) : i.pedidosCerrados ? (
          <Tag>Pedidos cerrados</Tag>
        ) : (
          <Button size="small" icon={<PlusOutlined />} onClick={() => agregar(i)}>Agregar</Button>
        ),
    },
  ];

  const columnasStock: ColumnsType<ItemStock> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (n: string, s) => (
        <>
          <div>{n}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[s.presentacion, s.proveedorNombre, `bulto x ${s.unidadesPorBulto}`].filter(Boolean).join(' · ')}
          </Typography.Text>
        </>
      ),
    },
    { title: 'Hay', dataIndex: 'cantidad', align: 'right', render: (c: number) => <b>{c} u.</b> },
    { title: 'Precio unidad', dataIndex: 'precioUnitario', align: 'right', render: formatearPesos },
    {
      width: 110,
      render: (_, s) =>
        enPedido.has(claveStock(s.productoId)) ? (
          <Typography.Text type="secondary">Agregado</Typography.Text>
        ) : (
          <Button size="small" icon={<PlusOutlined />} onClick={() => agregarStock(s)}>Agregar</Button>
        ),
    },
  ];

  const columnasLineas: ColumnsType<Linea> = [
    {
      title: 'Producto',
      dataIndex: 'descripcion',
      render: (d: string, l) => (
        <>
          <div>{d}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[l.presentacion, l.proveedorNombre, `bulto x ${l.unidadesPorBulto}`].filter(Boolean).join(' · ')}
          </Typography.Text>
          {l.productoStockId != null ? (
            <div style={{ fontSize: 12 }}>
              <Tag color="purple" icon={<InboxOutlined />}>Del depósito</Tag>
              <Typography.Text type={cantidad(l) > maximoStock(l.productoStockId) ? 'danger' : 'secondary'}>
                hay {maximoStock(l.productoStockId)} u.
              </Typography.Text>
            </div>
          ) : (
            <NotaBulto b={bultosConEstePedido.get(l.itemListaId!)} />
          )}
        </>
      ),
    },
    {
      title: 'Bultos',
      width: 100,
      render: (_, l) => (
        <InputNumber min={0} precision={0} value={l.bultos} disabled={!editable} style={{ width: 80 }}
          onChange={(v) => cambiar(l.clave, 'bultos', v)} />
      ),
    },
    {
      title: 'Unidades',
      width: 100,
      render: (_, l) => (
        <InputNumber min={0} precision={0} value={l.unidades} disabled={!editable} style={{ width: 80 }}
          onChange={(v) => cambiar(l.clave, 'unidades', v)} />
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
            onClick={() => setLineas((ls) => ls.filter((x) => x.clave !== l.clave))} />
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

        {editable && (
          <Card size="small" title={<><InboxOutlined /> Stock del depósito ({deposito.length})</>}
            extra={<Typography.Text type="secondary">Lo que tenemos guardado: se vende hasta agotarlo</Typography.Text>}>
            {deposito.length === 0 ? (
              <Typography.Text type="secondary">No hay nada en el depósito.</Typography.Text>
            ) : (
              <>
                {deposito.length > 5 && (
                  <Input allowClear prefix={<SearchOutlined />} placeholder="Buscar en el depósito"
                    value={busquedaStock} onChange={(e) => setBusquedaStock(e.target.value)} style={{ marginBottom: 8 }} />
                )}
                <Table size="small" columns={columnasStock} dataSource={resultadosStock} rowKey="productoId"
                  pagination={{ pageSize: 5, hideOnSinglePage: true }} />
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
            <Table size="small" columns={columnasLineas} dataSource={lineas} rowKey="clave" pagination={false} />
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

        {editable && (
          <BultosAbiertos filas={[...bultosConEstePedido.values()]} onCompletar={completar}
            titulo="Bultos abiertos de la semana (contando este pedido)" />
        )}
      </Flex>
    </AppLayout>
  );
}
