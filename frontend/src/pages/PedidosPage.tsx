import { useCallback, useEffect, useRef, useState } from 'react';
import { Button, Card, Col, DatePicker, Flex, Popconfirm, Row, Select, Space, Statistic, Table, Tag, Tooltip, Typography, message } from 'antd';
import { CheckOutlined, CloseOutlined, EditOutlined, EyeOutlined, FileTextOutlined, PlusOutlined, PrinterOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import dayjs, { type Dayjs } from 'dayjs';
import { Link, useNavigate } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { CobroModal } from '../components/CobroModal';
import { buscarPedidos, bultosDeLaSemana, cancelarPedido, entregarPedido } from '../api/pedidos';
import { BultosAbiertos } from '../components/BultosAbiertos';
import { ItemMovil } from '../components/ItemMovil';
import { useEsCelular } from '../hooks/useEsCelular';
import { listarClientes } from '../api/clientes';
import { listarUsuarios } from '../api/usuarios';
import { mensajeDeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ESTADOS_PEDIDO, type BultoConsolidado, type Cliente, type EstadoPedido, type Pedido, type Usuario } from '../types';
import { formatearFecha, formatearPesos } from '../utils/formato';

export function PedidosPage() {
  const navigate = useNavigate();
  const { hasRole } = useAuth();
  const puedeTomar = hasRole('DUENO', 'VENDEDOR');
  // El vendedor no ve costos: el backend se los manda en null.
  const verCostos = hasRole('DUENO');
  const esCelular = useEsCelular();
  const [pedidos, setPedidos] = useState<Pedido[]>([]);
  const [clientes, setClientes] = useState<Cliente[]>([]);
  const [cargando, setCargando] = useState(true);
  const [estado, setEstado] = useState<EstadoPedido | undefined>('PENDIENTE');
  const [clienteId, setClienteId] = useState<number>();
  const [vendedorId, setVendedorId] = useState<number>();
  const [vendedores, setVendedores] = useState<Usuario[]>([]);
  const [rango, setRango] = useState<[Dayjs, Dayjs] | null>([dayjs().subtract(30, 'day'), dayjs()]);

  const [bultos, setBultos] = useState<BultoConsolidado[]>([]);
  const [cargandoBultos, setCargandoBultos] = useState(true);

  const cargar = useCallback(() => {
    setCargando(true);
    bultosDeLaSemana().then(setBultos).catch(() => undefined).finally(() => setCargandoBultos(false));
    buscarPedidos({
      estado,
      clienteId,
      vendedorId,
      desde: rango?.[0].format('YYYY-MM-DD'),
      hasta: rango?.[1].format('YYYY-MM-DD'),
    })
      .then(setPedidos)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los pedidos')))
      .finally(() => setCargando(false));
  }, [estado, clienteId, vendedorId, rango]);

  useEffect(cargar, [cargar]);
  useEffect(() => {
    listarClientes().then(setClientes).catch(() => undefined);
    // Solo el dueño filtra por vendedor (el vendedor ya ve solo los suyos).
    if (verCostos) {
      listarUsuarios().then((us) => setVendedores(us.filter((u) => u.rol === 'DUENO' || u.rol === 'VENDEDOR'))).catch(() => undefined);
    }
  }, [verCostos]);

  async function accion(fn: (id: number) => Promise<Pedido>, id: number, ok: string): Promise<boolean> {
    try {
      await fn(id);
      message.success(ok);
      cargar();
      return true;
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo actualizar el pedido'));
      return false;
    }
  }

  // Al entregar se ofrece cobrar en el momento; si no, queda en la cuenta corriente.
  // "Entregado" abre la ventana de cobro: el pedido se marca entregado recién al confirmar ahí
  // (cobrando o "Entregar sin cobrar"). Si se cierra o se sale de la pantalla, sigue pendiente.
  const [cobrando, setCobrando] = useState<Pedido | null>(null);
  const entregados = useRef(new Set<number>());

  /** Marca el pedido entregado una sola vez (si el cobro falla y se reintenta, no lo vuelve a entregar). */
  async function entregarUnaVez(p: Pedido): Promise<boolean> {
    if (entregados.current.has(p.id)) return true;
    const ok = await accion(entregarPedido, p.id, 'Pedido entregado');
    if (ok) entregados.current.add(p.id);
    return ok;
  }

  const vigentes = pedidos.filter((p) => p.estado !== 'CANCELADO');
  const total = vigentes.reduce((s, p) => s + p.total, 0);
  const costo = vigentes.reduce((s, p) => s + (p.costoTotal ?? 0), 0);
  const ganancia = total - costo;

  const columnas: ColumnsType<Pedido> = [
    { title: 'N°', dataIndex: 'id', width: 70 },
    { title: 'Fecha', dataIndex: 'fecha', render: formatearFecha },
    { title: 'Cliente', dataIndex: 'clienteNombre' },
    { title: 'Vendedor', dataIndex: 'vendedorNombre' },
    { title: 'Productos', dataIndex: 'cantidadItems', align: 'right' },
    { title: 'Total', dataIndex: 'total', align: 'right', render: (t: number) => <b>{formatearPesos(t)}</b> },
    ...(verCostos
      ? ([
          { title: 'Costo', dataIndex: 'costoTotal', align: 'right', render: (c: number | null) => formatearPesos(c ?? 0) },
          {
            title: 'Ganancia',
            align: 'right',
            render: (_, p) => <Typography.Text type="success">{formatearPesos(p.total - (p.costoTotal ?? 0))}</Typography.Text>,
          },
        ] as ColumnsType<Pedido>)
      : []),
    {
      title: 'Estado',
      dataIndex: 'estado',
      render: (e: EstadoPedido) => <Tag color={ESTADOS_PEDIDO[e].color}>{ESTADOS_PEDIDO[e].label}</Tag>,
    },
    {
      width: 170,
      render: (_, p) => (
        <Space size={0}>
          <Tooltip title={p.estado === 'PENDIENTE' && puedeTomar ? 'Editar' : 'Ver'}>
            <Button type="text" icon={p.estado === 'PENDIENTE' && puedeTomar ? <EditOutlined /> : <EyeOutlined />}
              onClick={() => navigate(`/pedidos/${p.id}`)} />
          </Tooltip>
          <Tooltip title="Remito">
            <Button type="text" icon={<FileTextOutlined />} onClick={() => window.open(`/pedidos/${p.id}/remito`, '_blank')} />
          </Tooltip>
          {p.estado === 'PENDIENTE' && puedeTomar && (
            <>
              <Tooltip title="Entregar y cobrar">
                <Button type="text" icon={<CheckOutlined />} onClick={() => setCobrando(p)} />
              </Tooltip>
              <Popconfirm title="¿Cancelar el pedido?" okText="Cancelar pedido" cancelText="Volver" okButtonProps={{ danger: true }}
                onConfirm={() => accion(cancelarPedido, p.id, 'Pedido cancelado')}>
                <Tooltip title="Cancelar"><Button type="text" danger icon={<CloseOutlined />} /></Tooltip>
              </Popconfirm>
            </>
          )}
        </Space>
      ),
    },
  ];

  return (
    <AppLayout>
      <Card
        title="Pedidos"
        extra={
          puedeTomar && (
            <Link to="/pedidos/nuevo">
              <Button type="primary" size={esCelular ? 'large' : undefined} icon={<PlusOutlined />}>Nuevo pedido</Button>
            </Link>
          )
        }
      >
        <Flex gap={12} wrap align="center" style={{ marginBottom: 16 }}>
          <Select style={{ width: 170 }} value={estado ?? 'TODOS'} onChange={(v) => setEstado(v === 'TODOS' ? undefined : (v as EstadoPedido))}
            options={[{ value: 'TODOS', label: 'Todos los estados' }, ...Object.entries(ESTADOS_PEDIDO).map(([value, e]) => ({ value, label: e.label }))]} />
          {verCostos && (
            <Select style={{ width: esCelular ? '100%' : 200 }} value={vendedorId ?? 0} onChange={(v) => setVendedorId(v || undefined)}
              options={[{ value: 0, label: 'Todos los vendedores' }, ...vendedores.map((u) => ({ value: u.id, label: u.nombre }))]} />
          )}
          <Select allowClear showSearch optionFilterProp="label" placeholder="Cliente" style={{ width: esCelular ? '100%' : 240 }}
            value={clienteId} onChange={setClienteId} options={clientes.map((c) => ({ value: c.id, label: c.nombre }))} />
          <DatePicker.RangePicker value={rango} format="DD/MM/YYYY"
            onChange={(v) => setRango(v && v[0] && v[1] ? [v[0], v[1]] : null)} />
          <Typography.Text type="secondary">
            {pedidos.length} pedidos · {formatearPesos(total)}
          </Typography.Text>
          {vigentes.length > 0 && (
            <Tooltip title="Abre los remitos de los pedidos que estás viendo (sin los cancelados), uno por hoja, para imprimirlos o guardarlos en un PDF">
              <Button icon={<PrinterOutlined />}
                onClick={() => window.open(`/pedidos/remitos?ids=${vigentes.map((p) => p.id).join(',')}`, '_blank')}>
                Imprimir remitos ({vigentes.length})
              </Button>
            </Tooltip>
          )}
        </Flex>
        {verCostos && (
          <Row gutter={16} style={{ marginBottom: 16 }}>
            <Col xs={12} md={6}><Statistic title="Vendido (precio de venta)" value={formatearPesos(total)} /></Col>
            <Col xs={12} md={6}><Statistic title="Costo (lo que se paga al proveedor)" value={formatearPesos(costo)} /></Col>
            <Col xs={12} md={6}><Statistic title="Ganancia" value={formatearPesos(ganancia)} styles={{ content: { color: '#3f8600' } }} /></Col>
            <Col xs={12} md={6}><Statistic title="Margen sobre el costo" value={costo > 0 ? `${((ganancia / costo) * 100).toFixed(1)} %` : '—'} /></Col>
          </Row>
        )}
        {esCelular ? (
          pedidos.map((p) => (
            <ItemMovil key={p.id} onClick={() => navigate(`/pedidos/${p.id}`)}
              titulo={<>N° {p.id} · {p.clienteNombre}</>}
              detalle={<>{formatearFecha(p.fecha)} · {p.cantidadItems} productos · {p.vendedorNombre}{' '}
                <Tag color={ESTADOS_PEDIDO[p.estado].color}>{ESTADOS_PEDIDO[p.estado].label}</Tag></>}
              accion={<Typography.Text strong>{formatearPesos(p.total)}</Typography.Text>}>
              {p.estado === 'PENDIENTE' && puedeTomar && (
                <Flex gap={8} style={{ marginTop: 8 }} onClick={(e) => e.stopPropagation()}>
                  <Button icon={<CheckOutlined />} onClick={() => setCobrando(p)}>Entregar</Button>
                  <Button icon={<FileTextOutlined />} onClick={() => window.open(`/pedidos/${p.id}/remito`, '_blank')}>Remito</Button>
                </Flex>
              )}
            </ItemMovil>
          ))
        ) : (
          <Table columns={columnas} dataSource={pedidos} rowKey="id" loading={cargando} pagination={{ pageSize: 50 }} />
        )}
      </Card>
      <Flex vertical gap={16} style={{ marginTop: 16 }}>
        <BultosAbiertos filas={bultos} cargando={cargandoBultos} />
      </Flex>
      <CobroModal
        abierto={cobrando != null}
        cliente={cobrando && { id: cobrando.clienteId, nombre: cobrando.clienteNombre }}
        pedidoId={cobrando?.id}
        montoSugerido={cobrando?.total}
        titulo={cobrando ? `Entregar pedido N° ${cobrando.id} — ${cobrando.clienteNombre}` : undefined}
        textoCancelar="Volver"
        textoCobrar="Entregar y cobrar"
        antesDeCobrar={() => entregarUnaVez(cobrando!)}
        sinCobrar={{
          texto: 'Entregar sin cobrar',
          onClick: async () => { if (await entregarUnaVez(cobrando!)) setCobrando(null); },
        }}
        onCerrar={() => setCobrando(null)}
        onCobrado={() => { setCobrando(null); cargar(); }}
      />
    </AppLayout>
  );
}
