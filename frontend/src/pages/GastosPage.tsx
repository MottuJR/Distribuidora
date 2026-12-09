import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Button, Card, Checkbox, Col, DatePicker, Divider, Flex, Form, Input, InputNumber, Modal, Radio, Row, Select, Space, Statistic, Switch,
  Table, Tag, Tooltip, Typography, Upload, message,
} from 'antd';
import { EditOutlined, PaperClipOutlined, PlusOutlined, StopOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import dayjs, { type Dayjs } from 'dayjs';
import { useSearchParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import {
  MEDIOS_GASTO, TIPOS_PAGO, actualizarGasto, adjuntarComprobanteGasto, anularGasto, buscarGastos, crearCategoriaGasto, crearGasto, listarCategoriasGasto,
  type CategoriaGasto, type Gasto, type MedioGasto, type TipoPago,
} from '../api/gastos';
import { cuentaDeEmpleado, listarEmpleados, type Consumo, type Empleado } from '../api/empleados';
import { abrirComprobante, listarCuentas } from '../api/cobros';
import { mensajeDeError } from '../api/client';
import { ItemMovil } from '../components/ItemMovil';
import { useEsCelular } from '../hooks/useEsCelular';
import type { CuentaDestino } from '../types';
import { formatearPesos } from '../utils/formato';

interface FormGasto {
  fecha: Dayjs;
  categoriaId: number;
  descripcion: string;
  monto: number;
  medio: MedioGasto;
  cuentaId?: number;
  empleadoId?: number;
  tipoPago?: TipoPago;
  consumoIds?: number[];
}

const fechaCorta = (f: string) => dayjs(f).format('DD/MM/YYYY');

export function GastosPage() {
  const esCelular = useEsCelular();
  const [rango, setRango] = useState<[Dayjs, Dayjs]>([dayjs().startOf('month'), dayjs()]);
  const [categoriaId, setCategoriaId] = useState<number>();
  const [verAnulados, setVerAnulados] = useState(false);
  const [gastos, setGastos] = useState<Gasto[]>([]);
  const [categorias, setCategorias] = useState<CategoriaGasto[]>([]);
  const [cuentas, setCuentas] = useState<CuentaDestino[]>([]);
  const [cargando, setCargando] = useState(true);

  const [editando, setEditando] = useState<Gasto | null>(null);
  const [modalAbierto, setModalAbierto] = useState(false);
  const [form] = Form.useForm<FormGasto>();
  const medio = Form.useWatch('medio', form);
  const [guardando, setGuardando] = useState(false);
  const [nuevaCategoria, setNuevaCategoria] = useState('');
  // Comprobante elegido en el formulario: se sube después de guardar el gasto.
  const [archivo, setArchivo] = useState<File | null>(null);

  const [anulando, setAnulando] = useState<Gasto | null>(null);
  const [motivo, setMotivo] = useState('');

  // Sueldos y adelantos: a qué empleado, y qué consumos pendientes se le descuentan.
  const [empleados, setEmpleados] = useState<Empleado[]>([]);
  const [pendientes, setPendientes] = useState<Consumo[]>([]);
  const categoriaElegida = Form.useWatch('categoriaId', form);
  const empleadoElegido = Form.useWatch('empleadoId', form);
  const montoElegido = Form.useWatch('monto', form) ?? 0;
  const consumosElegidos = Form.useWatch('consumoIds', form) ?? [];
  const esSueldo = categorias.find((c) => c.id === categoriaElegida)?.esSueldo ?? false;
  const descuento = pendientes.filter((c) => consumosElegidos.includes(c.id)).reduce((s, c) => s + c.total, 0);
  const [params, setParams] = useSearchParams();

  const cargar = useCallback(() => {
    setCargando(true);
    buscarGastos(rango[0].format('YYYY-MM-DD'), rango[1].format('YYYY-MM-DD'), categoriaId)
      .then(setGastos)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los gastos')))
      .finally(() => setCargando(false));
  }, [rango, categoriaId]);
  useEffect(cargar, [cargar]);
  useEffect(() => {
    listarCategoriasGasto().then(setCategorias).catch(() => undefined);
    listarCuentas().then(setCuentas).catch(() => undefined);
    listarEmpleados().then(setEmpleados).catch(() => undefined);
  }, []);

  // Al elegir el empleado (cargando un pago nuevo) se traen sus consumos pendientes para descontar.
  useEffect(() => {
    if (!modalAbierto || editando || !esSueldo || !empleadoElegido) {
      setPendientes([]);
      return;
    }
    cuentaDeEmpleado(empleadoElegido)
      .then((c) => setPendientes(c.consumos.filter((x) => x.estado === 'PENDIENTE')))
      .catch(() => setPendientes([]));
  }, [modalAbierto, editando, esSueldo, empleadoElegido]);

  // Desde la ficha del empleado: /gastos?pagar=ID abre el pago ya armado.
  useEffect(() => {
    const pagar = Number(params.get('pagar'));
    const sueldos = categorias.find((c) => c.esSueldo && c.activa);
    if (!pagar || !sueldos) return;
    setParams({}, { replace: true });
    setEditando(null);
    const nombre = empleados.find((e) => e.id === pagar)?.nombre ?? '';
    setArchivo(null);
    form.setFieldsValue({
      fecha: dayjs(), categoriaId: sueldos.id, descripcion: `Sueldo ${nombre}`.trim(), monto: undefined, medio: 'EFECTIVO',
      cuentaId: undefined, empleadoId: pagar, tipoPago: 'SUELDO', consumoIds: [],
    });
    setModalAbierto(true);
  }, [params, setParams, categorias, empleados, form]);

  function cambiosDelForm(cambios: Partial<FormGasto>, v: FormGasto) {
    if (!('empleadoId' in cambios || 'tipoPago' in cambios)) return;
    if ('empleadoId' in cambios) form.setFieldValue('consumoIds', []);
    // Detalle automático mientras no lo hayan escrito a mano.
    const automatico = !v.descripcion || /^(Sueldo|Adelanto)( |$)/.test(v.descripcion);
    const nombre = empleados.find((e) => e.id === v.empleadoId)?.nombre;
    if (automatico && v.tipoPago) form.setFieldValue('descripcion', `${TIPOS_PAGO[v.tipoPago]}${nombre ? ' ' + nombre : ''}`);
  }

  const visibles = gastos.filter((g) => verAnulados || !g.anulado);
  const validos = gastos.filter((g) => !g.anulado);
  const total = validos.reduce((s, g) => s + g.monto, 0);
  const porCategoria = useMemo(() => {
    const m = new Map<string, number>();
    for (const g of gastos) if (!g.anulado) m.set(g.categoriaNombre, (m.get(g.categoriaNombre) ?? 0) + g.monto);
    return [...m].sort((a, b) => b[1] - a[1]);
  }, [gastos]);

  function abrir(g: Gasto | null) {
    setEditando(g);
    setArchivo(null);
    form.setFieldsValue(g
      ? {
        fecha: dayjs(g.fecha), categoriaId: g.categoriaId, descripcion: g.descripcion, monto: g.monto, medio: g.medio,
        cuentaId: g.cuentaId ?? undefined, empleadoId: g.empleadoId ?? undefined, tipoPago: g.tipoPago ?? undefined, consumoIds: [],
      }
      : {
        fecha: dayjs(), categoriaId: undefined, descripcion: '', monto: undefined, medio: 'EFECTIVO', cuentaId: undefined,
        empleadoId: undefined, tipoPago: 'SUELDO', consumoIds: [],
      });
    setModalAbierto(true);
  }

  async function guardar() {
    const v = await form.validateFields();
    setGuardando(true);
    const payload = {
      fecha: v.fecha.format('YYYY-MM-DD'), categoriaId: v.categoriaId, descripcion: v.descripcion, monto: v.monto, medio: v.medio,
      cuentaId: v.medio === 'TRANSFERENCIA' ? v.cuentaId ?? null : null,
      empleadoId: esSueldo ? v.empleadoId ?? null : null,
      tipoPago: esSueldo ? v.tipoPago ?? null : null,
      consumoIds: esSueldo && !editando ? v.consumoIds ?? [] : [],
    };
    try {
      const guardado = editando ? await actualizarGasto(editando.id, payload) : await crearGasto(payload);
      if (archivo && v.medio === 'TRANSFERENCIA') {
        try {
          await adjuntarComprobanteGasto(guardado.id, archivo);
        } catch (err) {
          message.error(mensajeDeError(err, 'Se guardó el gasto, pero no se pudo subir el comprobante'));
        }
      }
      message.success(editando ? 'Gasto actualizado' : 'Gasto cargado');
      setModalAbierto(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el gasto'));
    } finally {
      setGuardando(false);
    }
  }

  async function agregarCategoria() {
    const nombre = nuevaCategoria.trim();
    if (!nombre) return;
    try {
      const c = await crearCategoriaGasto(nombre);
      setCategorias((cs) => [...cs, c].sort((a, b) => a.nombre.localeCompare(b.nombre)));
      form.setFieldValue('categoriaId', c.id);
      setNuevaCategoria('');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo crear la categoría'));
    }
  }

  async function confirmarAnulacion() {
    if (!anulando) return;
    try {
      await anularGasto(anulando.id, motivo);
      message.success('Gasto anulado');
      setAnulando(null);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo anular el gasto'));
    }
  }

  async function subirComprobante(g: Gasto, f: File) {
    try {
      await adjuntarComprobanteGasto(g.id, f);
      message.success('Comprobante adjuntado');
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo subir el comprobante'));
    }
  }

  // Ver el comprobante si tiene; si es una transferencia sin comprobante, adjuntarlo ahí mismo.
  const comprobante = (g: Gasto) => g.comprobanteId != null ? (
    <Tooltip title="Ver comprobante">
      <Button type="text" icon={<PaperClipOutlined />}
        onClick={(e) => { e.stopPropagation(); abrirComprobante(g.comprobanteId!).catch(() => message.error('No se pudo abrir el comprobante')); }} />
    </Tooltip>
  ) : g.medio === 'TRANSFERENCIA' && !g.anulado && (
    <span onClick={(e) => e.stopPropagation()}>
      <Upload accept="image/*,application/pdf" maxCount={1} showUploadList={false}
        beforeUpload={(f) => { subirComprobante(g, f); return false; }}>
        <Tooltip title="Adjuntar comprobante">
          <Button type="text" icon={<PaperClipOutlined />} style={{ opacity: 0.45 }} />
        </Tooltip>
      </Upload>
    </span>
  );

  const acciones = (g: Gasto) => !g.anulado && (
    <Space size={0}>
      <Tooltip title="Editar"><Button type="text" icon={<EditOutlined />} onClick={(e) => { e.stopPropagation(); abrir(g); }} /></Tooltip>
      <Tooltip title="Anular">
        <Button type="text" danger icon={<StopOutlined />} onClick={(e) => { e.stopPropagation(); setAnulando(g); setMotivo(''); }} />
      </Tooltip>
    </Space>
  );

  const columnas: ColumnsType<Gasto> = [
    { title: 'Fecha', dataIndex: 'fecha', render: fechaCorta, width: 110 },
    { title: 'Categoría', dataIndex: 'categoriaNombre' },
    {
      title: 'Detalle',
      render: (_, g) => (
        <>
          {g.descripcion}
          {g.empleadoNombre && <Tag color="purple" style={{ marginLeft: 6 }}>{g.empleadoNombre}</Tag>}
        </>
      ),
    },
    {
      title: 'Medio',
      render: (_, g) => [MEDIOS_GASTO[g.medio], g.cuentaNombre].filter(Boolean).join(' · '),
    },
    {
      title: 'Monto',
      dataIndex: 'monto',
      align: 'right',
      render: (m: number, g) => (g.anulado ? <Typography.Text delete type="secondary">{formatearPesos(m)}</Typography.Text> : (
        <>
          <b>{formatearPesos(m)}</b>
          {g.descuentoConsumos > 0 && (
            <div><Typography.Text type="secondary" style={{ fontSize: 12 }}>
              En mano {formatearPesos(g.enMano)} (−{formatearPesos(g.descuentoConsumos)} consumos)
            </Typography.Text></div>
          )}
        </>
      )),
    },
    { title: 'Cargó', dataIndex: 'usuarioNombre' },
    {
      title: 'Estado',
      render: (_, g) => (g.anulado ? <Tooltip title={g.motivoAnulacion}><Tag color="red">Anulado</Tag></Tooltip> : null),
    },
    { width: 130, render: (_, g) => <Flex>{comprobante(g)}{acciones(g)}</Flex> },
  ];

  return (
    <AppLayout>
      <Card title="Gastos" extra={<Button type="primary" icon={<PlusOutlined />} size={esCelular ? 'large' : undefined} onClick={() => abrir(null)}>Cargar gasto</Button>}>
        <Flex gap={12} wrap align="center" style={{ marginBottom: 16 }}>
          <DatePicker.RangePicker value={rango} format="DD/MM/YYYY" allowClear={false}
            onChange={(v) => v && v[0] && v[1] && setRango([v[0], v[1]])} />
          <Select allowClear placeholder="Categoría" style={{ width: esCelular ? '100%' : 260 }} value={categoriaId} onChange={setCategoriaId}
            options={categorias.map((c) => ({ value: c.id, label: c.nombre }))} />
          <Space><Switch checked={verAnulados} onChange={setVerAnulados} /><Typography.Text>Ver anulados</Typography.Text></Space>
        </Flex>

        <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
          <Col xs={24} md={6}>
            <Statistic title="Total gastado" value={formatearPesos(total)} styles={{ content: { color: '#cf1322' } }} />
            <Typography.Text type="secondary">{validos.length} gastos</Typography.Text>
          </Col>
          <Col xs={24} md={18}>
            <Flex gap={8} wrap>
              {porCategoria.map(([nombre, monto]) => (
                <Tag key={nombre} style={{ padding: '4px 8px', fontSize: 13 }}>
                  {nombre}: <b>{formatearPesos(monto)}</b> ({total ? Math.round((monto / total) * 100) : 0}%)
                </Tag>
              ))}
            </Flex>
          </Col>
        </Row>

        {esCelular ? (
          visibles.length === 0 ? <Typography.Text type="secondary">No hay gastos en el período</Typography.Text>
            : visibles.map((g) => (
              <ItemMovil key={g.id} onClick={() => !g.anulado && abrir(g)}
                titulo={<>{g.descripcion} {g.anulado && <Tag color="red">Anulado</Tag>}</>}
                detalle={`${fechaCorta(g.fecha)} · ${g.empleadoNombre ?? g.categoriaNombre} · ${[MEDIOS_GASTO[g.medio], g.cuentaNombre].filter(Boolean).join(' ')}`
                  + (g.descuentoConsumos > 0 ? ` · en mano ${formatearPesos(g.enMano)}` : '')}
                accion={<Flex align="center">
                  <Typography.Text strong delete={g.anulado}>{formatearPesos(g.monto)}</Typography.Text>
                  {comprobante(g)}
                  {!g.anulado && <Button type="text" danger icon={<StopOutlined />}
                    onClick={(e) => { e.stopPropagation(); setAnulando(g); setMotivo(''); }} />}
                </Flex>} />
            ))
        ) : (
          <Table columns={columnas} dataSource={visibles} rowKey="id" loading={cargando} pagination={{ pageSize: 50 }}
            locale={{ emptyText: 'No hay gastos en el período' }} />
        )}
      </Card>

      <Modal open={modalAbierto} title={editando ? 'Editar gasto' : 'Cargar gasto'} okText="Guardar" cancelText="Volver"
        confirmLoading={guardando} onOk={guardar} onCancel={() => setModalAbierto(false)} destroyOnHidden>
        <Form form={form} layout="vertical" onValuesChange={cambiosDelForm}>
          <Flex gap={12} wrap>
            <Form.Item name="fecha" label="Fecha" rules={[{ required: true, message: 'Elegí la fecha' }]}>
              <DatePicker format="DD/MM/YYYY" allowClear={false} disabledDate={(d) => d.isAfter(dayjs(), 'day')} />
            </Form.Item>
            <Form.Item name="monto" label="Monto" rules={[{ required: true, message: 'Ingresá el monto' }]} style={{ flex: 1 }}>
              <InputNumber min={0.01} precision={2} prefix="$" inputMode="decimal" style={{ width: '100%' }} />
            </Form.Item>
          </Flex>
          <Form.Item name="categoriaId" label="Categoría" rules={[{ required: true, message: 'Elegí la categoría' }]}>
            <Select showSearch optionFilterProp="label" placeholder="Elegí o creá una"
              options={categorias.filter((c) => c.activa).map((c) => ({ value: c.id, label: c.nombre }))}
              popupRender={(menu) => (
                <>
                  {menu}
                  <Divider style={{ margin: '8px 0' }} />
                  <Flex gap={8} style={{ padding: '0 8px 4px' }}>
                    <Input placeholder="Nueva categoría" value={nuevaCategoria} onChange={(e) => setNuevaCategoria(e.target.value)}
                      onKeyDown={(e) => e.stopPropagation()} />
                    <Button icon={<PlusOutlined />} onClick={agregarCategoria}>Agregar</Button>
                  </Flex>
                </>
              )} />
          </Form.Item>
          {esSueldo && (
            <>
              <Flex gap={12} wrap>
                <Form.Item name="empleadoId" label="Empleado" rules={[{ required: true, message: 'Elegí a quién' }]} style={{ flex: 1, minWidth: 200 }}>
                  <Select showSearch optionFilterProp="label" placeholder="A quién se le pagó"
                    options={empleados.filter((e) => e.activo || e.id === empleadoElegido).map((e) => ({ value: e.id, label: e.nombre }))} />
                </Form.Item>
                <Form.Item name="tipoPago" label="Qué es" rules={[{ required: true }]}>
                  <Radio.Group optionType="button" options={Object.entries(TIPOS_PAGO).map(([value, label]) => ({ value, label }))} />
                </Form.Item>
              </Flex>
              {pendientes.length > 0 && (
                <Card size="small" style={{ marginBottom: 16, background: 'var(--ant-color-warning-bg, #fffbe6)', borderColor: 'var(--ant-color-warning-border, #ffe58f)' }}
                  title="Sacó del depósito y lo debe: ¿se lo descontás?">
                  <Form.Item name="consumoIds" style={{ marginBottom: 8 }}>
                    <Checkbox.Group style={{ display: 'flex', flexDirection: 'column', gap: 4 }}
                      options={pendientes.map((c) => ({
                        value: c.id,
                        label: `${fechaCorta(c.fecha)} · ${c.cantidad} × ${c.productoNombre} · ${formatearPesos(c.total)}`,
                      }))} />
                  </Form.Item>
                  <Flex gap={8} wrap>
                    <Button size="small" onClick={() => form.setFieldValue('consumoIds', pendientes.map((c) => c.id))}>Todos</Button>
                    <Button size="small" onClick={() => form.setFieldValue('consumoIds', [])}>Ninguno</Button>
                  </Flex>
                  {descuento > 0 && (
                    <Typography.Paragraph style={{ margin: '8px 0 0' }}>
                      Se descuenta <b>{formatearPesos(descuento)}</b> · En mano: <b style={{ color: montoElegido - descuento < 0 ? '#cf1322' : undefined }}>
                        {formatearPesos(montoElegido - descuento)}</b>
                    </Typography.Paragraph>
                  )}
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                    Lo que no descontás sigue pendiente. Para regalarlo, bonificalo desde Empleados.
                  </Typography.Text>
                </Card>
              )}
              {editando && editando.descuentoConsumos > 0 && (
                <Typography.Paragraph type="secondary">
                  En este pago se descontaron {formatearPesos(editando.descuentoConsumos)} de consumos.
                </Typography.Paragraph>
              )}
            </>
          )}
          <Form.Item name="descripcion" label="Detalle" rules={[{ required: true, whitespace: true, message: 'Contá qué fue' }]}>
            <Input maxLength={300} placeholder="Ej: nafta camioneta, sueldo semana de Juan, alquiler depósito" />
          </Form.Item>
          <Form.Item name="medio" label="Cómo se pagó">
            <Radio.Group optionType="button" options={Object.entries(MEDIOS_GASTO).map(([value, label]) => ({ value, label }))} />
          </Form.Item>
          {medio === 'TRANSFERENCIA' && (
            <Form.Item name="cuentaId" label="Desde qué cuenta (opcional)">
              <Select allowClear placeholder="Cuenta" options={cuentas.map((c) => ({ value: c.id, label: c.nombre }))} />
            </Form.Item>
          )}
          {medio === 'TRANSFERENCIA' && (
            <Flex gap={8} wrap align="center">
              <Upload accept="image/*,application/pdf" maxCount={1} showUploadList={false}
                beforeUpload={(f) => { setArchivo(f); return false; }}>
                <Button icon={<PaperClipOutlined />} type={archivo ? 'primary' : 'default'} ghost={!!archivo}>
                  {archivo ? archivo.name.slice(0, 24)
                    : editando?.comprobanteId ? 'Reemplazar comprobante' : 'Comprobante (opcional)'}
                </Button>
              </Upload>
              {editando?.comprobanteId != null && !archivo && (
                <Button type="link" onClick={() => abrirComprobante(editando.comprobanteId!).catch(() => message.error('No se pudo abrir el comprobante'))}>
                  Ver el actual
                </Button>
              )}
            </Flex>
          )}
        </Form>
      </Modal>

      <Modal open={anulando != null} title={anulando ? `Anular gasto: ${anulando.descripcion} (${formatearPesos(anulando.monto)})` : undefined}
        okText="Anular" cancelText="Volver" okButtonProps={{ danger: true, disabled: !motivo.trim() }}
        onOk={confirmarAnulacion} onCancel={() => setAnulando(null)}>
        <Typography.Paragraph type="secondary">El gasto no se borra: queda como anulado y deja de contar.</Typography.Paragraph>
        <Input.TextArea rows={2} maxLength={300} placeholder="Motivo" value={motivo} onChange={(e) => setMotivo(e.target.value)} />
      </Modal>
    </AppLayout>
  );
}
