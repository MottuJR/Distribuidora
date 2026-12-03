import { useCallback, useEffect, useState } from 'react';
import {
  Alert, Button, Card, DatePicker, Drawer, Flex, Form, Input, InputNumber, Modal, Segmented, Select, Statistic,
  Switch, Table, Tabs, Tag, Tooltip, Typography, Upload, message,
} from 'antd';
import { EditOutlined, PaperClipOutlined, PlusOutlined, ProfileOutlined, StopOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import dayjs, { type Dayjs } from 'dayjs';
import { AppLayout } from '../layout/AppLayout';
import { abrirComprobante, actualizarCuenta, crearCuenta, listarCuentas, type CuentaDestinoPayload } from '../api/cobros';
import {
  actualizarSocio, adjuntarComprobanteSocio, anularMovimientoSocio, crearSocio, cuentaSocio, listarSocios, registrarMovimientoSocio, type SocioPayload,
} from '../api/socios';
import { mensajeDeError } from '../api/client';
import { useEsCelular } from '../hooks/useEsCelular';
import { ItemMovil } from '../components/ItemMovil';
import type { CuentaDestino, CuentaSocio, MovimientoSocio, Socio, TipoMedio, TipoMovimientoSocio } from '../types';
import { formatearPesos } from '../utils/formato';

/** Lo que se carga a mano, con lo que hace en el saldo. */
const TIPOS: { value: TipoMovimientoSocio; label: string; ayuda: string }[] = [
  { value: 'PRESTAMO', label: 'Nos prestó', ayuda: 'Puso plata para el negocio: le debemos.' },
  { value: 'DEVOLUCION', label: 'Le devolvimos', ayuda: 'Le pagamos parte de lo que nos prestó.' },
  { value: 'ENTREGA_COBRADO', label: 'Nos entregó lo cobrado', ayuda: 'Pasó a la caja la plata de clientes que entró a su cuenta.' },
  { value: 'PAGO_GASTO', label: 'Pagó un gasto', ayuda: 'Pagó algo del negocio de su bolsillo (si fue desde su cuenta y el gasto se cargó en Gastos, ya se cuenta solo).' },
];

/** Saldo del socio: + nos debe, − le debemos. */
function SaldoSocio({ socio }: { socio: Pick<Socio, 'esDueno' | 'saldo'> }) {
  if (socio.esDueno) return <Tag>Dueño · sin saldo</Tag>;
  if (Math.abs(socio.saldo) < 0.005) return <Typography.Text type="secondary">Al día</Typography.Text>;
  return socio.saldo > 0
    ? <Typography.Text style={{ color: '#d46b08' }}>Nos debe {formatearPesos(socio.saldo)}</Typography.Text>
    : <Typography.Text type="danger">Le debemos {formatearPesos(-socio.saldo)}</Typography.Text>;
}

function SaldoValor({ valor }: { valor: number | null }) {
  if (valor == null) return null;
  return <SaldoSocio socio={{ esDueno: false, saldo: valor }} />;
}

/**
 * Socios y cuentas para transferencias (solo el dueño). Cada socio lleva saldo: lo que los clientes
 * le transfirieron a sus cuentas (nos debe), lo que prestó (le debemos), devoluciones y entregas.
 */
export function CuentasPage() {
  const esCelular = useEsCelular();
  const [pestana, setPestana] = useState('socios');
  const [socios, setSocios] = useState<Socio[]>([]);
  const [cuentas, setCuentas] = useState<CuentaDestino[]>([]);
  const [cargando, setCargando] = useState(true);

  const cargar = useCallback(() => {
    Promise.all([listarSocios(), listarCuentas()])
      .then(([ss, cs]) => { setSocios(ss); setCuentas(cs); })
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar')))
      .finally(() => setCargando(false));
  }, []);
  useEffect(cargar, [cargar]);

  // --- Socio: alta y edición ---
  const [socioEditando, setSocioEditando] = useState<Socio | null>(null);
  const [socioModal, setSocioModal] = useState(false);
  const [formSocio] = Form.useForm<SocioPayload>();
  const [guardando, setGuardando] = useState(false);

  function abrirSocio(s: Socio | null) {
    setSocioEditando(s);
    formSocio.resetFields();
    formSocio.setFieldsValue(s ?? { esDueno: false, activo: true });
    setSocioModal(true);
  }

  async function guardarSocio() {
    const values = await formSocio.validateFields();
    setGuardando(true);
    try {
      if (socioEditando) await actualizarSocio(socioEditando.id, values);
      else await crearSocio(values);
      message.success('Socio guardado');
      setSocioModal(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el socio'));
    } finally {
      setGuardando(false);
    }
  }

  // --- Cuenta (para transferencias): alta y edición ---
  const [cuentaEditando, setCuentaEditando] = useState<CuentaDestino | null>(null);
  const [cuentaModal, setCuentaModal] = useState(false);
  const [formCuenta] = Form.useForm<CuentaDestinoPayload>();

  function abrirCuenta(c: CuentaDestino | null) {
    setCuentaEditando(c);
    formCuenta.resetFields();
    formCuenta.setFieldsValue(c ?? { activa: true, socioId: null });
    setCuentaModal(true);
  }

  async function guardarCuenta() {
    const values = await formCuenta.validateFields();
    setGuardando(true);
    try {
      const payload = { ...values, socioId: values.socioId ?? null };
      if (cuentaEditando) await actualizarCuenta(cuentaEditando.id, payload);
      else await crearCuenta(payload);
      message.success('Cuenta guardada');
      setCuentaModal(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar la cuenta'));
    } finally {
      setGuardando(false);
    }
  }

  // --- Cuenta de un socio: movimientos ---
  const [ficha, setFicha] = useState<CuentaSocio | null>(null);
  const [movModal, setMovModal] = useState(false);
  const [mov, setMov] = useState<{ tipo: TipoMovimientoSocio; medio: TipoMedio; monto: number | null; fecha: Dayjs; detalle: string; archivo: File | null }>(
    { tipo: 'PRESTAMO', medio: 'EFECTIVO', monto: null, fecha: dayjs(), detalle: '', archivo: null });
  const [anulando, setAnulando] = useState<MovimientoSocio | null>(null);
  const [motivo, setMotivo] = useState('');

  function verCuenta(s: Socio) {
    setFicha({ socio: s, movimientos: [] });
    cuentaSocio(s.id).then(setFicha).catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la cuenta')));
  }

  async function guardarMovimiento() {
    if (!ficha || !mov.monto) return;
    setGuardando(true);
    try {
      let cuenta = await registrarMovimientoSocio(ficha.socio.id, {
        tipo: mov.tipo, medio: mov.medio, monto: mov.monto, fecha: mov.fecha.format('YYYY-MM-DD'), detalle: mov.detalle.trim() || null,
      });
      setFicha(cuenta);
      message.success('Movimiento cargado');
      // El comprobante se sube después, al movimiento recién creado (el de id más alto).
      if (mov.medio === 'TRANSFERENCIA' && mov.archivo) {
        const nuevo = Math.max(...cuenta.movimientos.map((m) => m.movimientoId ?? 0));
        try {
          cuenta = await adjuntarComprobanteSocio(nuevo, mov.archivo);
          setFicha(cuenta);
        } catch (err) {
          message.error(mensajeDeError(err, 'Se cargó el movimiento, pero no se pudo subir el comprobante'));
        }
      }
      setMovModal(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo cargar el movimiento'));
    } finally {
      setGuardando(false);
    }
  }

  async function confirmarAnulacion() {
    if (!anulando?.movimientoId || !motivo.trim()) return;
    try {
      setFicha(await anularMovimientoSocio(anulando.movimientoId, motivo.trim()));
      message.success('Movimiento anulado');
      setAnulando(null);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo anular'));
    }
  }

  const nombreSocio = (id: number | null) => (id == null ? 'De la distribuidora' : socios.find((s) => s.id === id)?.nombre ?? '—');
  const nosDeben = socios.filter((s) => !s.esDueno && s.saldo > 0).reduce((a, s) => a + s.saldo, 0);
  const lesDebemos = socios.filter((s) => !s.esDueno && s.saldo < 0).reduce((a, s) => a - s.saldo, 0);

  const columnasSocios: ColumnsType<Socio> = [
    {
      title: 'Nombre',
      dataIndex: 'nombre',
      render: (n: string, s) => <>{n} {!s.activo && <Tag>Inactivo</Tag>}</>,
    },
    { title: 'Sus cuentas', render: (_, s) => (s.cuentas.length ? s.cuentas.join(', ') : <Typography.Text type="secondary">Solo efectivo</Typography.Text>) },
    { title: 'Entró a sus cuentas', dataIndex: 'cobradoEnCuentas', align: 'right', render: formatearPesos },
    { title: 'Saldo', align: 'right', render: (_, s) => <SaldoSocio socio={s} /> },
    {
      width: 100,
      render: (_, s) => (
        <Flex>
          <Tooltip title="Ver su cuenta"><Button type="text" icon={<ProfileOutlined />} onClick={() => verCuenta(s)} /></Tooltip>
          <Tooltip title="Editar"><Button type="text" icon={<EditOutlined />} onClick={() => abrirSocio(s)} /></Tooltip>
        </Flex>
      ),
    },
  ];

  const columnasCuentas: ColumnsType<CuentaDestino> = [
    { title: 'Nombre', dataIndex: 'nombre' },
    { title: 'De quién', dataIndex: 'socioId', render: (id: number | null) => nombreSocio(id) },
    { title: 'Titular', dataIndex: 'titular', render: (v) => v ?? '—' },
    { title: 'Alias / CBU', dataIndex: 'aliasCbu', render: (v) => v ?? '—' },
    {
      title: 'Estado',
      dataIndex: 'activa',
      render: (a: boolean) => <Tag color={a ? 'green' : 'default'}>{a ? 'Activa' : 'Inactiva'}</Tag>,
    },
    { width: 60, render: (_, c) => <Button type="text" icon={<EditOutlined />} onClick={() => abrirCuenta(c)} /> },
  ];

  const anular = (m: MovimientoSocio) => m.movimientoId != null && !m.anulado && (
    <Tooltip title="Anular">
      <Button type="text" danger size="small" icon={<StopOutlined />} onClick={() => { setAnulando(m); setMotivo(''); }} />
    </Tooltip>
  );
  async function subirComprobante(m: MovimientoSocio, archivo: File) {
    try {
      setFicha(await adjuntarComprobanteSocio(m.movimientoId!, archivo));
      message.success('Comprobante adjuntado');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo subir el comprobante'));
    }
  }
  // Ver el comprobante si tiene (también los de los cobros); si es una transferencia cargada a mano sin
  // comprobante, adjuntarlo.
  const comprobante = (m: MovimientoSocio) => m.comprobanteId != null ? (
    <Tooltip title="Ver comprobante">
      <Button type="text" size="small" icon={<PaperClipOutlined />}
        onClick={() => abrirComprobante(m.comprobanteId!).catch(() => message.error('No se pudo abrir el comprobante'))} />
    </Tooltip>
  ) : m.movimientoId != null && m.medio === 'TRANSFERENCIA' && !m.anulado && (
    <Upload accept="image/*,application/pdf" maxCount={1} showUploadList={false}
      beforeUpload={(f) => { subirComprobante(m, f); return false; }}>
      <Tooltip title="Adjuntar comprobante">
        <Button type="text" size="small" icon={<PaperClipOutlined />} style={{ opacity: 0.45 }} />
      </Tooltip>
    </Upload>
  );
  const descripcion = (m: MovimientoSocio) => (
    <>
      {m.anulado ? <Typography.Text delete>{m.descripcion}</Typography.Text> : m.descripcion}
      {m.anulado && <Tooltip title={m.motivoAnulacion}> <Tag color="red">Anulado {formatearPesos(m.debe || m.haber)}</Tag></Tooltip>}
    </>
  );
  const quien = (m: MovimientoSocio) =>
    `${m.medio === 'EFECTIVO' ? 'Efectivo' : 'Transferencia'} · ${m.origen === 'COBRO' ? 'cobró' : 'cargó'} ${m.usuarioNombre}`;

  const columnasMovimientos: ColumnsType<MovimientoSocio> = [
    { title: 'Fecha', dataIndex: 'fecha', width: 100, render: (f: string) => dayjs(f).format('DD/MM/YYYY') },
    { title: 'Movimiento', render: (_, m) => descripcion(m) },
    { title: 'Cómo / quién', render: (_, m) => <Typography.Text type="secondary" style={{ fontSize: 12 }}>{quien(m)}</Typography.Text> },
    { title: 'A favor nuestro', dataIndex: 'debe', align: 'right', render: (v: number) => (v ? formatearPesos(v) : '') },
    { title: 'A favor del socio', dataIndex: 'haber', align: 'right', render: (v: number) => (v ? formatearPesos(v) : '') },
    ...(ficha?.socio.esDueno ? [] : [{ title: 'Saldo', align: 'right' as const, render: (_: unknown, m: MovimientoSocio) => <SaldoValor valor={m.saldo} /> }]),
    { width: 76, render: (_, m) => <Flex>{comprobante(m)}{anular(m)}</Flex> },
  ];

  const tablaSocios = esCelular ? (
    <div>
      {socios.map((s) => (
        <ItemMovil key={s.id} onClick={() => verCuenta(s)} titulo={<>{s.nombre} {!s.activo && <Tag>Inactivo</Tag>}</>}
          detalle={s.cuentas.length ? s.cuentas.join(', ') : 'Solo efectivo'}
          accion={<SaldoSocio socio={s} />} />
      ))}
      {socios.length === 0 && <Typography.Text type="secondary">Todavía no hay socios.</Typography.Text>}
    </div>
  ) : (
    <Table columns={columnasSocios} dataSource={socios} rowKey="id" loading={cargando} pagination={false}
      locale={{ emptyText: 'Todavía no hay socios' }} />
  );

  const tablaCuentas = esCelular ? (
    <div>
      {cuentas.map((c) => (
        <ItemMovil key={c.id} onClick={() => abrirCuenta(c)} titulo={c.nombre}
          detalle={[nombreSocio(c.socioId), c.aliasCbu].filter(Boolean).join(' · ')}
          accion={!c.activa && <Tag>Inactiva</Tag>} />
      ))}
    </div>
  ) : (
    <Table columns={columnasCuentas} dataSource={cuentas} rowKey="id" loading={cargando} pagination={false} />
  );

  return (
    <AppLayout>
      <Card title="Socios y cuentas">
        <Tabs activeKey={pestana} onChange={setPestana} tabBarExtraContent={pestana === 'socios'
          ? <Button type="primary" icon={<PlusOutlined />} onClick={() => abrirSocio(null)}>{esCelular ? 'Socio' : 'Nuevo socio'}</Button>
          : <Button type="primary" icon={<PlusOutlined />} onClick={() => abrirCuenta(null)}>{esCelular ? 'Cuenta' : 'Nueva cuenta'}</Button>}
          items={[
            {
              key: 'socios',
              label: 'Socios',
              children: (
                <>
                  <Typography.Paragraph type="secondary">
                    Lo que los clientes le transfieren a la cuenta de un socio es plata del negocio: suma a lo que <b>nos debe</b>.
                    Lo que presta suma a lo que <b>le debemos</b>. Los gastos pagados desde su cuenta se descuentan solos.
                    Los dueños no llevan saldo.
                  </Typography.Paragraph>
                  <Flex gap={esCelular ? 16 : 40} wrap style={{ marginBottom: 16 }}>
                    <Statistic title="Nos deben" value={formatearPesos(nosDeben)} styles={{ content: { color: '#d46b08' } }} />
                    <Statistic title="Les debemos" value={formatearPesos(lesDebemos)} styles={{ content: { color: '#cf1322' } }} />
                  </Flex>
                  {tablaSocios}
                </>
              ),
            },
            {
              key: 'cuentas',
              label: 'Cuentas para transferencias',
              children: (
                <>
                  <Typography.Paragraph type="secondary">
                    Las cuentas a las que les pueden transferir los clientes. Al cobrar se elige a cuál transfirió. Si la cuenta es de
                    un socio, lo cobrado se suma a su saldo.
                  </Typography.Paragraph>
                  {tablaCuentas}
                </>
              ),
            },
          ]} />
      </Card>

      <Drawer size={esCelular ? '100%' : 900} open={ficha != null} onClose={() => setFicha(null)}
        title={ficha && <>{ficha.socio.nombre} {ficha.socio.esDueno && <Tag>Dueño</Tag>}</>}
        extra={ficha && !ficha.socio.esDueno && (
          <Button type="primary" icon={<PlusOutlined />} onClick={() => {
            setMov({ tipo: 'PRESTAMO', medio: 'EFECTIVO', monto: null, fecha: dayjs(), detalle: '', archivo: null });
            setMovModal(true);
          }}>{esCelular ? 'Cargar' : 'Cargar movimiento'}</Button>
        )}>
        {ficha && (
          <>
            <Flex gap={esCelular ? 16 : 40} wrap style={{ marginBottom: 16 }}>
              <Statistic title="Saldo" valueRender={() => <SaldoSocio socio={ficha.socio} />} />
              <Statistic title="Entró a sus cuentas" value={formatearPesos(ficha.socio.cobradoEnCuentas)} />
            </Flex>
            {ficha.socio.esDueno && (
              <Alert type="info" showIcon style={{ marginBottom: 12 }}
                title="Es dueño: lo que entra a sus cuentas es del negocio y no queda como deuda." />
            )}
            {esCelular ? (
              ficha.movimientos.map((m, i) => (
                <ItemMovil key={i} titulo={descripcion(m)}
                  detalle={<>{dayjs(m.fecha).format('DD/MM/YYYY')} · {quien(m)}</>}
                  accion={<Flex vertical align="end">
                    {m.debe ? <span>+{formatearPesos(m.debe)} a favor nuestro</span> : <Typography.Text type="danger">+{formatearPesos(m.haber)} a favor del socio</Typography.Text>}
                    <span style={{ fontSize: 12 }}><SaldoValor valor={m.saldo} /></span>
                    <Flex>{comprobante(m)}{anular(m)}</Flex>
                  </Flex>} />
              ))
            ) : (
              <Table size="small" columns={columnasMovimientos} dataSource={ficha.movimientos}
                // Un cobro repartido en dos cuentas del socio da dos filas con el mismo cobro: la clave es la posición.
                rowKey={(m) => String(ficha.movimientos.indexOf(m))} pagination={{ pageSize: 20, hideOnSinglePage: true }}
                locale={{ emptyText: 'Sin movimientos' }} />
            )}
          </>
        )}
      </Drawer>

      <Modal title={ficha ? `Cargar movimiento — ${ficha.socio.nombre}` : ''} open={movModal} onCancel={() => setMovModal(false)}
        onOk={guardarMovimiento} okText="Guardar" confirmLoading={guardando} okButtonProps={{ disabled: !mov.monto }}>
        <Flex vertical gap={12}>
          <Select value={mov.tipo} onChange={(tipo) => setMov({ ...mov, tipo })} options={TIPOS.map((t) => ({ value: t.value, label: t.label }))} />
          <Typography.Text type="secondary">{TIPOS.find((t) => t.value === mov.tipo)?.ayuda}</Typography.Text>
          <Flex gap={12} wrap align="center">
            <Segmented value={mov.medio} onChange={(medio) => setMov({ ...mov, medio: medio as TipoMedio })}
              options={[{ label: 'Efectivo', value: 'EFECTIVO' }, { label: 'Transferencia', value: 'TRANSFERENCIA' }]} />
            <InputNumber min={0.01} precision={2} prefix="$" style={{ width: 180 }} value={mov.monto}
              onChange={(monto) => setMov({ ...mov, monto })} />
            <DatePicker value={mov.fecha} format="DD/MM/YYYY" allowClear={false} disabledDate={(d) => d.isAfter(dayjs(), 'day')}
              onChange={(fecha) => setMov({ ...mov, fecha: fecha ?? dayjs() })} />
          </Flex>
          {mov.medio === 'TRANSFERENCIA' && (
            <Upload accept="image/*,application/pdf" maxCount={1} showUploadList={false}
              beforeUpload={(f) => { setMov({ ...mov, archivo: f }); return false; }}>
              <Button icon={<PaperClipOutlined />} type={mov.archivo ? 'primary' : 'default'} ghost={!!mov.archivo}>
                {mov.archivo ? mov.archivo.name.slice(0, 24) : 'Comprobante (opcional)'}
              </Button>
            </Upload>
          )}
          <Input placeholder="Detalle (opcional)" maxLength={300} value={mov.detalle} onChange={(e) => setMov({ ...mov, detalle: e.target.value })} />
        </Flex>
      </Modal>

      <Modal title="Anular movimiento" open={anulando != null} onCancel={() => setAnulando(null)} onOk={confirmarAnulacion}
        okText="Anular" okButtonProps={{ danger: true, disabled: !motivo.trim() }}>
        <Typography.Paragraph type="secondary">
          No se borra: queda a la vista como anulado y deja de contar en el saldo.
        </Typography.Paragraph>
        <Input.TextArea rows={2} maxLength={300} placeholder="Motivo" value={motivo} onChange={(e) => setMotivo(e.target.value)} />
      </Modal>

      <Modal title={socioEditando ? 'Editar socio' : 'Nuevo socio'} open={socioModal} onCancel={() => setSocioModal(false)}
        onOk={guardarSocio} confirmLoading={guardando}>
        <Form form={formSocio} layout="vertical">
          <Form.Item name="nombre" label="Nombre" rules={[{ required: true, message: 'Ingresá el nombre' }]}><Input /></Form.Item>
          <Form.Item name="telefono" label="Teléfono"><Input /></Form.Item>
          <Form.Item name="notas" label="Notas"><Input.TextArea rows={2} maxLength={500} /></Form.Item>
          <Form.Item name="esDueno" label="Es dueño" valuePropName="checked"
            extra="Los dueños no llevan saldo: lo que entra a sus cuentas es del negocio.">
            <Switch />
          </Form.Item>
          {socioEditando && <Form.Item name="activo" label="Activo" valuePropName="checked"><Switch /></Form.Item>}
        </Form>
      </Modal>

      <Modal title={cuentaEditando ? 'Editar cuenta' : 'Nueva cuenta'} open={cuentaModal} onCancel={() => setCuentaModal(false)}
        onOk={guardarCuenta} confirmLoading={guardando}>
        <Form form={formCuenta} layout="vertical">
          <Form.Item name="nombre" label="Nombre" extra="Cómo la reconocen, ej: MP Juan, Banco Nación empresa"
            rules={[{ required: true, message: 'Ingresá el nombre' }]}>
            <Input />
          </Form.Item>
          <Form.Item name="socioId" label="De quién es" extra="Si es de un socio, lo que le transfieran los clientes suma a lo que nos debe.">
            <Select allowClear placeholder="De la distribuidora"
              options={socios.map((s) => ({ value: s.id, label: s.nombre + (s.esDueno ? ' (dueño)' : '') }))} />
          </Form.Item>
          <Form.Item name="titular" label="Titular"><Input /></Form.Item>
          <Form.Item name="aliasCbu" label="Alias o CBU"><Input /></Form.Item>
          {cuentaEditando && (
            <Form.Item name="activa" label="Activa" valuePropName="checked"><Switch /></Form.Item>
          )}
        </Form>
      </Modal>
    </AppLayout>
  );
}
