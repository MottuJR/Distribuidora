import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Button, Card, Checkbox, Divider, Drawer, Flex, Form, Input, InputNumber, Modal, Select, Space, Statistic, Switch, Table, Tabs, Tag, Tooltip, Typography,
  message,
} from 'antd';
import { DeleteOutlined, DollarOutlined, EditOutlined, FileExcelOutlined, PlusOutlined, ProfileOutlined, SearchOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { useNavigate } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { CobroModal } from '../components/CobroModal';
import { NotaCreditoModal } from '../components/NotaCreditoModal';
import { ItemMovil } from '../components/ItemMovil';
import { useEsCelular } from '../hooks/useEsCelular';
import {
  actualizarCliente, crearCliente, guardarMargenesDeCliente, listarClientes, margenesDeCliente, type ClientePayload,
} from '../api/clientes';
import { listarProveedores } from '../api/proveedores';
import { listarCategorias } from '../api/categorias';
import { buscarPedidos } from '../api/pedidos';
import { cuentaCorriente, saldosClientes } from '../api/cobros';
import { mensajeDeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ESTADOS_PEDIDO, type Proveedor, type Cliente, type CuentaCorriente, type MovimientoCuenta, type EstadoPedido, type Pedido } from '../types';
import { formatearFecha, formatearPesos, normalizar } from '../utils/formato';

/** En un cobro, quién cobró; en un pedido, quién lo vendió; en una nota de crédito, quién la hizo. */
const quien = (m: MovimientoCuenta) => ({ COBRO: 'Cobró ', PEDIDO: 'Vendió ', NOTA_CREDITO: 'Hizo ' })[m.tipo] + m.usuarioNombre;
/** La nota de crédito se abre en otra pestaña para verla, imprimirla o anularla. */
const abrirNota = (m: MovimientoCuenta) => window.open(`/notas-credito/${m.referenciaId}`, '_blank');
/** Un cobro anulado queda tachado, con el motivo al pasar el mouse (o tocar), y no cuenta en el saldo. */
const descripcion = (m: MovimientoCuenta) => m.anulado ? (
  <>
    <Typography.Text delete type="secondary">{m.descripcion}</Typography.Text>{' '}
    <Tooltip title={m.motivoAnulacion}><Tag color="red">Anulado {formatearPesos(m.haber)}</Tag></Tooltip>
  </>
) : m.descripcion;
const monto = (v: number, m: MovimientoCuenta) => (v ? (m.anulado ? <Typography.Text delete type="secondary">{formatearPesos(v)}</Typography.Text> : formatearPesos(v)) : '');

/** Saldo con color: rojo si debe, verde si tiene a favor. */
function Saldo({ valor }: { valor: number }) {
  if (Math.abs(valor) < 0.005) return <Typography.Text type="secondary">$ 0</Typography.Text>;
  return valor > 0 ? (
    <Typography.Text type="danger">Debe {formatearPesos(valor)}</Typography.Text>
  ) : (
    <Typography.Text type="success">A favor {formatearPesos(-valor)}</Typography.Text>
  );
}

export function ClientesPage() {
  const { hasRole } = useAuth();
  const puedeEditar = hasRole('DUENO', 'VENDEDOR');
  const esCelular = useEsCelular();
  const navigate = useNavigate();
  const [clientes, setClientes] = useState<Cliente[]>([]);
  const [saldos, setSaldos] = useState<Map<number, number>>(new Map());
  const [cargando, setCargando] = useState(true);
  const [busqueda, setBusqueda] = useState('');
  const [soloDeudores, setSoloDeudores] = useState(false);
  const [editando, setEditando] = useState<Cliente | null>(null);
  const [modalAbierto, setModalAbierto] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [form] = Form.useForm<ClientePayload>();
  // Márgenes especiales por proveedor (solo el dueño): ej. EMACOR 2% en Mariano Max.
  const esDueno = hasRole('DUENO');
  const [proveedores, setProveedores] = useState<Proveedor[]>([]);
  const [categorias, setCategorias] = useState<{ id: number; nombre: string }[]>([]);
  // Cada margen especial apunta a "P:<proveedorId>" o "C:<categoriaId>".
  const [margenes, setMargenes] = useState<{ clave?: string; margenPorcentaje: number | null }[]>([]);
  useEffect(() => {
    if (esDueno) listarProveedores().then(setProveedores).catch(() => undefined);
    if (esDueno) listarCategorias().then(setCategorias).catch(() => undefined);
  }, [esDueno]);

  // Ficha del cliente: cuenta corriente + pedidos.
  const [ficha, setFicha] = useState<Cliente | null>(null);
  const [cuenta, setCuenta] = useState<CuentaCorriente | null>(null);
  const [pedidos, setPedidos] = useState<Pedido[] | null>(null);
  const [cobrando, setCobrando] = useState(false);
  const [haciendoNota, setHaciendoNota] = useState(false);

  const cargar = useCallback(() => {
    Promise.all([listarClientes(), saldosClientes()])
      .then(([cs, ss]) => {
        setClientes(cs);
        setSaldos(new Map(ss.map((s) => [s.clienteId, s.saldo])));
      })
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los clientes')))
      .finally(() => setCargando(false));
  }, []);

  useEffect(cargar, [cargar]);

  const cargarFicha = useCallback((cliente: Cliente) => {
    setCuenta(null);
    setPedidos(null);
    cuentaCorriente(cliente.id).then(setCuenta).catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la cuenta')));
    buscarPedidos({ clienteId: cliente.id }).then(setPedidos).catch(() => setPedidos([]));
  }, []);

  function abrirFicha(cliente: Cliente) {
    setFicha(cliente);
    cargarFicha(cliente);
  }

  const filtrados = useMemo(() => {
    const texto = normalizar(busqueda.trim());
    return clientes.filter(
      (c) =>
        (!soloDeudores || (saldos.get(c.id) ?? 0) > 0.005) &&
        (!texto || [c.nombre, c.direccion, c.localidad, c.telefono].some((v) => v && normalizar(v).includes(texto))),
    );
  }, [clientes, saldos, busqueda, soloDeudores]);

  const totalDeuda = [...saldos.values()].filter((s) => s > 0).reduce((a, b) => a + b, 0);

  function abrir(cliente: Cliente | null) {
    setEditando(cliente);
    form.resetFields();
    form.setFieldsValue(cliente ?? { activo: true });
    setMargenes([]);
    if (esDueno && cliente) {
      margenesDeCliente(cliente.id)
        .then((ms) => setMargenes(ms.map((m) => ({
          clave: m.categoriaId != null ? `C:${m.categoriaId}` : `P:${m.proveedorId}`, margenPorcentaje: m.margenPorcentaje,
        }))))
        .catch(() => undefined);
    }
    setModalAbierto(true);
  }

  async function guardar() {
    const values = await form.validateFields();
    const incompletos = margenes.some((m) => !m.clave || m.margenPorcentaje == null);
    if (esDueno && incompletos) {
      message.warning('Completá a qué va y el margen de cada margen especial (o sacalo)');
      return;
    }
    setGuardando(true);
    try {
      const guardado = editando ? await actualizarCliente(editando.id, values) : await crearCliente(values);
      if (esDueno) {
        await guardarMargenesDeCliente(guardado.id, margenes.map((m) => {
          const id = Number(m.clave!.slice(2));
          const deCategoria = m.clave!.startsWith('C:');
          return { proveedorId: deCategoria ? null : id, categoriaId: deCategoria ? id : null, margenPorcentaje: m.margenPorcentaje! };
        }));
      }
      if (ficha?.id === guardado.id) setFicha(guardado);
      message.success('Cliente guardado');
      setModalAbierto(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el cliente'));
    } finally {
      setGuardando(false);
    }
  }

  const columnas: ColumnsType<Cliente> = [
    { title: 'Nombre', dataIndex: 'nombre' },
    { title: 'Teléfono', dataIndex: 'telefono', render: (v) => v ?? '—' },
    { title: 'Dirección', dataIndex: 'direccion', render: (v, c) => [v, c.localidad].filter(Boolean).join(', ') || '—' },
    {
      title: 'Cuenta corriente',
      align: 'right',
      sorter: (a, b) => (saldos.get(a.id) ?? 0) - (saldos.get(b.id) ?? 0),
      render: (_, c) => <Saldo valor={saldos.get(c.id) ?? 0} />,
    },
    {
      title: 'Estado',
      dataIndex: 'activo',
      render: (activo: boolean) => <Tag color={activo ? 'green' : 'default'}>{activo ? 'Activo' : 'Inactivo'}</Tag>,
    },
    {
      width: 100,
      render: (_, c) => (
        <Space size={0}>
          <Tooltip title="Cuenta corriente y pedidos">
            <Button type="text" icon={<ProfileOutlined />} onClick={() => abrirFicha(c)} />
          </Tooltip>
          {puedeEditar && <Button type="text" icon={<EditOutlined />} onClick={() => abrir(c)} />}
        </Space>
      ),
    },
  ];

  return (
    <AppLayout>
      <Card
        title="Clientes"
        extra={
          <Flex gap={8} align="center" wrap>
            {!esCelular && <Typography.Text type="secondary">Deuda total: {formatearPesos(totalDeuda)}</Typography.Text>}
            {puedeEditar && (
              <Button type="primary" icon={<PlusOutlined />} onClick={() => abrir(null)}>Nuevo cliente</Button>
            )}
          </Flex>
        }
      >
        {esCelular && <Typography.Paragraph type="secondary">Deuda total: {formatearPesos(totalDeuda)}</Typography.Paragraph>}
        <Flex gap={12} align="center" wrap style={{ marginBottom: 16 }}>
          <Input allowClear prefix={<SearchOutlined />} placeholder="Buscar por nombre, dirección o teléfono"
            style={{ width: esCelular ? '100%' : 320 }} value={busqueda} onChange={(e) => setBusqueda(e.target.value)} />
          <Checkbox checked={soloDeudores} onChange={(e) => setSoloDeudores(e.target.checked)}>Solo los que deben</Checkbox>
        </Flex>
        {esCelular ? (
          filtrados.map((c) => (
            <ItemMovil key={c.id} onClick={() => abrirFicha(c)}
              titulo={<>{c.nombre} {!c.activo && <Tag>Inactivo</Tag>}</>}
              detalle={[[c.direccion, c.localidad].filter(Boolean).join(', '), c.telefono].filter(Boolean).join(' · ') || undefined}
              accion={<Saldo valor={saldos.get(c.id) ?? 0} />} />
          ))
        ) : (
          <Table columns={columnas} dataSource={filtrados} rowKey="id" loading={cargando} pagination={{ pageSize: 50 }} />
        )}
      </Card>

      <Drawer size={esCelular ? '100%' : 760} open={ficha != null} onClose={() => setFicha(null)} title={ficha?.nombre}
        extra={puedeEditar && (
          <Space>
            <Button icon={<EditOutlined />} aria-label="Editar cliente" onClick={() => ficha && abrir(ficha)}>
              {esCelular ? null : 'Editar'}
            </Button>
            {esDueno && (
              <Button icon={<FileExcelOutlined />} onClick={() => setHaciendoNota(true)}>{esCelular ? 'N. crédito' : 'Nota de crédito'}</Button>
            )}
            <Button type="primary" icon={<DollarOutlined />} onClick={() => setCobrando(true)}>{esCelular ? 'Cobrar' : 'Registrar cobro'}</Button>
          </Space>
        )}>
        {cuenta && (
          <Flex gap={esCelular ? 16 : 40} wrap style={{ marginBottom: 16 }}>
            <Statistic title="Saldo" valueRender={() => <Saldo valor={cuenta.saldo.saldo} />} />
            {/* El vendedor solo necesita saber si debe o tiene a favor; los totales históricos son del dueño. */}
            {!hasRole('VENDEDOR') && <Statistic title="Entregado" value={formatearPesos(cuenta.saldo.totalEntregado)} />}
            {!hasRole('VENDEDOR') && <Statistic title="Cobrado" value={formatearPesos(cuenta.saldo.totalCobrado)} />}
            {!hasRole('VENDEDOR') && cuenta.saldo.totalNotasCredito > 0 && (
              <Statistic title="Notas de crédito" value={formatearPesos(cuenta.saldo.totalNotasCredito)} />
            )}
          </Flex>
        )}
        <Tabs
          items={[
            {
              key: 'cuenta',
              label: 'Cuenta corriente',
              children: esCelular ? (
                (cuenta?.movimientos ?? []).map((m) => (
                  <ItemMovil key={m.tipo + m.referenciaId + (m.anulado ? 'A' : '')} titulo={descripcion(m)}
                    onClick={m.tipo === 'NOTA_CREDITO' && esDueno ? () => abrirNota(m) : undefined}
                    detalle={`${formatearFecha(m.fecha)} · ${quien(m)}`}
                    accion={<Flex vertical align="end">
                      {m.debe ? <Typography.Text>+{formatearPesos(m.debe)}</Typography.Text>
                        : <Typography.Text type={m.anulado ? 'secondary' : 'success'} delete={m.anulado}>−{formatearPesos(m.haber)}</Typography.Text>}
                      <span style={{ fontSize: 12 }}>saldo <Saldo valor={m.saldo} /></span>
                    </Flex>} />
                ))
              ) : (
                <Table size="small" rowKey={(m) => m.tipo + m.referenciaId + (m.anulado ? 'A' : '')} loading={cuenta == null}
                  onRow={(m) => (m.tipo === 'NOTA_CREDITO' && esDueno
                    ? { onClick: () => abrirNota(m), style: { cursor: 'pointer' }, title: 'Ver, imprimir o anular' } : {})}
                  dataSource={cuenta?.movimientos ?? []} pagination={{ pageSize: 20 }}
                  locale={{ emptyText: 'Sin movimientos' }}
                  columns={[
                    { title: 'Fecha', dataIndex: 'fecha', render: formatearFecha },
                    { title: 'Movimiento', render: (_, m) => descripcion(m) },
                    { title: 'Quién', render: (_, m) => quien(m) },
                    { title: 'Debe', dataIndex: 'debe', align: 'right', render: monto },
                    { title: 'Haber', dataIndex: 'haber', align: 'right', render: monto },
                    { title: 'Saldo', dataIndex: 'saldo', align: 'right', render: (v: number) => <Saldo valor={v} /> },
                  ]} />
              ),
            },
            {
              key: 'pedidos',
              label: 'Pedidos',
              children: esCelular ? (
                (pedidos ?? []).map((p) => (
                  <ItemMovil key={p.id} onClick={() => navigate(`/pedidos/${p.id}`)} titulo={`Pedido N° ${p.id}`}
                    detalle={<>{formatearFecha(p.fecha)} <Tag color={ESTADOS_PEDIDO[p.estado].color}>{ESTADOS_PEDIDO[p.estado].label}</Tag></>}
                    accion={<Typography.Text strong>{formatearPesos(p.total)}</Typography.Text>} />
                ))
              ) : (
                <Table size="small" rowKey="id" loading={pedidos == null} dataSource={pedidos ?? []}
                  pagination={{ pageSize: 20 }}
                  onRow={(p) => ({ onClick: () => navigate(`/pedidos/${p.id}`), style: { cursor: 'pointer' } })}
                  columns={[
                    { title: 'N°', dataIndex: 'id', width: 70 },
                    { title: 'Fecha', dataIndex: 'fecha', render: formatearFecha },
                    { title: 'Vendedor', dataIndex: 'vendedorNombre' },
                    { title: 'Total', dataIndex: 'total', align: 'right', render: formatearPesos },
                    {
                      title: 'Estado',
                      dataIndex: 'estado',
                      render: (e: EstadoPedido) => <Tag color={ESTADOS_PEDIDO[e].color}>{ESTADOS_PEDIDO[e].label}</Tag>,
                    },
                  ]} />
              ),
            },
          ]}
        />
      </Drawer>

      {ficha && esDueno && (
        <NotaCreditoModal open={haciendoNota} clienteId={ficha.id} clienteNombre={ficha.nombre}
          onCerrar={() => setHaciendoNota(false)}
          onCreada={() => {
            setHaciendoNota(false);
            cargarFicha(ficha);
            cargar();
          }} />
      )}

      <CobroModal
        abierto={cobrando}
        cliente={ficha}
        montoSugerido={cuenta && cuenta.saldo.saldo > 0 ? cuenta.saldo.saldo : undefined}
        onCerrar={() => setCobrando(false)}
        onCobrado={() => {
          setCobrando(false);
          if (ficha) cargarFicha(ficha);
          cargar();
        }}
      />

      <Modal title={editando ? 'Editar cliente' : 'Nuevo cliente'} open={modalAbierto}
        onCancel={() => setModalAbierto(false)} onOk={guardar} confirmLoading={guardando}>
        <Typography.Paragraph type="secondary">Solo el nombre es obligatorio.</Typography.Paragraph>
        <Form form={form} layout="vertical">
          <Form.Item name="nombre" label="Nombre o comercio" rules={[{ required: true, message: 'Ingresá el nombre' }]}>
            <Input />
          </Form.Item>
          <Flex gap={12}>
            <Form.Item name="telefono" label="Teléfono" style={{ flex: 1 }}><Input /></Form.Item>
            <Form.Item name="cuit" label="CUIT" style={{ flex: 1 }}><Input /></Form.Item>
          </Flex>
          <Flex gap={12}>
            <Form.Item name="direccion" label="Dirección" style={{ flex: 2 }}><Input /></Form.Item>
            <Form.Item name="localidad" label="Localidad" style={{ flex: 1 }}><Input /></Form.Item>
          </Flex>
          <Form.Item name="email" label="Email" rules={[{ type: 'email', message: 'Email inválido' }]}><Input /></Form.Item>
          <Form.Item name="notas" label="Notas"><Input.TextArea rows={2} maxLength={500} /></Form.Item>
          {editando && (
            <Form.Item name="activo" label="Activo" valuePropName="checked"><Switch /></Form.Item>
          )}
        </Form>
        {esDueno && (
          <>
            <Divider style={{ margin: '12px 0' }} />
            <Typography.Text strong>Margen especial</Typography.Text>
            <Typography.Paragraph type="secondary" style={{ fontSize: 12, marginBottom: 8 }}>
              A este cliente se le vende al costo más este margen, en lugar del margen del producto, la categoría o el
              general. Por proveedor vale para toda su lista; por categoría, para esos productos de cualquier proveedor, y
              gana sobre el del proveedor (ej. Mariano Max 2% y Sodas 3%: las sodas van al 3%). Sin ninguno, paga los
              precios normales.
            </Typography.Paragraph>
            {margenes.map((m, i) => (
              <Flex key={i} gap={8} align="center" style={{ marginBottom: 8 }}>
                <Select
                  placeholder="Proveedor o categoría"
                  style={{ flex: 1, minWidth: 0 }}
                  showSearch
                  optionFilterProp="label"
                  value={m.clave}
                  options={[
                    { label: 'Proveedor (toda la lista)', title: 'proveedores', options: proveedores.map((p) => ({ value: `P:${p.id}`, label: p.nombre })) },
                    { label: 'Categoría', title: 'categorias', options: categorias.map((c) => ({ value: `C:${c.id}`, label: c.nombre })) },
                  ].map((g) => ({ ...g, options: g.options.filter((o) => o.value === m.clave || !margenes.some((x) => x.clave === o.value)) }))
                    .filter((g) => g.options.length > 0)}
                  onChange={(v: string) => setMargenes(margenes.map((o, j) => (j === i ? { ...o, clave: v } : o)))}
                />
                <InputNumber
                  min={0} max={1000} precision={2} suffix="%" style={{ width: 110 }} placeholder="Margen"
                  value={m.margenPorcentaje}
                  onChange={(v) => setMargenes(margenes.map((o, j) => (j === i ? { ...o, margenPorcentaje: v } : o)))}
                />
                <Button type="text" danger icon={<DeleteOutlined />} aria-label="Sacar margen especial"
                  onClick={() => setMargenes(margenes.filter((_, j) => j !== i))} />
              </Flex>
            ))}
            {margenes.length < proveedores.length + categorias.length && (
              <Button size="small" icon={<PlusOutlined />}
                onClick={() => setMargenes([...margenes, { margenPorcentaje: null }])}>
                Agregar margen especial
              </Button>
            )}
          </>
        )}
      </Modal>
    </AppLayout>
  );
}
