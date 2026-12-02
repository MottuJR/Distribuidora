import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Button, Card, Col, DatePicker, Divider, Flex, Form, Input, InputNumber, Modal, Radio, Row, Select, Space, Statistic, Switch,
  Table, Tag, Tooltip, Typography, message,
} from 'antd';
import { EditOutlined, PlusOutlined, StopOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import dayjs, { type Dayjs } from 'dayjs';
import { AppLayout } from '../layout/AppLayout';
import {
  MEDIOS_GASTO, actualizarGasto, anularGasto, buscarGastos, crearCategoriaGasto, crearGasto, listarCategoriasGasto,
  type CategoriaGasto, type Gasto, type MedioGasto,
} from '../api/gastos';
import { listarCuentas } from '../api/cobros';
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

  const [anulando, setAnulando] = useState<Gasto | null>(null);
  const [motivo, setMotivo] = useState('');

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
  }, []);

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
    form.setFieldsValue(g
      ? { fecha: dayjs(g.fecha), categoriaId: g.categoriaId, descripcion: g.descripcion, monto: g.monto, medio: g.medio, cuentaId: g.cuentaId ?? undefined }
      : { fecha: dayjs(), categoriaId: undefined, descripcion: '', monto: undefined, medio: 'EFECTIVO', cuentaId: undefined });
    setModalAbierto(true);
  }

  async function guardar() {
    const v = await form.validateFields();
    setGuardando(true);
    const payload = {
      fecha: v.fecha.format('YYYY-MM-DD'), categoriaId: v.categoriaId, descripcion: v.descripcion, monto: v.monto, medio: v.medio,
      cuentaId: v.medio === 'TRANSFERENCIA' ? v.cuentaId ?? null : null,
    };
    try {
      if (editando) await actualizarGasto(editando.id, payload);
      else await crearGasto(payload);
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
    { title: 'Detalle', dataIndex: 'descripcion' },
    {
      title: 'Medio',
      render: (_, g) => [MEDIOS_GASTO[g.medio], g.cuentaNombre].filter(Boolean).join(' · '),
    },
    {
      title: 'Monto',
      dataIndex: 'monto',
      align: 'right',
      render: (m: number, g) => (g.anulado ? <Typography.Text delete type="secondary">{formatearPesos(m)}</Typography.Text> : <b>{formatearPesos(m)}</b>),
    },
    { title: 'Cargó', dataIndex: 'usuarioNombre' },
    {
      title: 'Estado',
      render: (_, g) => (g.anulado ? <Tooltip title={g.motivoAnulacion}><Tag color="red">Anulado</Tag></Tooltip> : null),
    },
    { width: 90, render: (_, g) => acciones(g) },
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
                detalle={`${fechaCorta(g.fecha)} · ${g.categoriaNombre} · ${[MEDIOS_GASTO[g.medio], g.cuentaNombre].filter(Boolean).join(' ')}`}
                accion={<Flex align="center">
                  <Typography.Text strong delete={g.anulado}>{formatearPesos(g.monto)}</Typography.Text>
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
        <Form form={form} layout="vertical">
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
