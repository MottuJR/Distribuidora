import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Badge, Button, Card, Checkbox, Flex, Form, Input, InputNumber, Modal, Radio, Segmented, Select, Space, Switch, Table, Tag,
  Tooltip, Typography, message,
} from 'antd';
import { CheckOutlined, EditOutlined, PlusOutlined, SearchOutlined, SwapOutlined } from '@ant-design/icons';
import { NuevoProductoModal } from '../components/NuevoProductoModal';
import type { ColumnsType } from 'antd/es/table';
import { useSearchParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import {
  aceptarNombreProveedor, actualizarProducto, buscarProductos, historialCostos, revisarLote,
  type ActualizarProductoPayload,
} from '../api/productos';
import { listarProveedores } from '../api/proveedores';
import { listarCategorias } from '../api/categorias';
import { mensajeDeError } from '../api/client';
import {
  ETIQUETA_ORIGEN_MARGEN, type Categoria, type EstadoRevision, type HistorialCosto, type Producto, type Proveedor,
} from '../types';
import { formatearFecha, formatearPesos, normalizar } from '../utils/formato';

type FiltroEstado = 'TODOS' | EstadoRevision;

export function ProductosPage() {
  const [searchParams] = useSearchParams();
  const [productos, setProductos] = useState<Producto[]>([]);
  const [proveedores, setProveedores] = useState<Proveedor[]>([]);
  const [categorias, setCategorias] = useState<Categoria[]>([]);
  const [cargando, setCargando] = useState(true);

  const [estado, setEstado] = useState<FiltroEstado>(
    searchParams.get('estado') === 'A_REVISAR' ? 'A_REVISAR' : 'TODOS',
  );
  const [proveedorId, setProveedorId] = useState<number>();
  const [categoriaId, setCategoriaId] = useState<number>();
  const [sinCategoria, setSinCategoria] = useState(false);
  const [rubro, setRubro] = useState<string>();
  const [busqueda, setBusqueda] = useState('');

  const [seleccion, setSeleccion] = useState<number[]>([]);
  const [categoriaLote, setCategoriaLote] = useState<number | null>(null);

  const [editando, setEditando] = useState<Producto | null>(null);
  const [historial, setHistorial] = useState<HistorialCosto[]>([]);
  const [guardando, setGuardando] = useState(false);
  const [nuevoAbierto, setNuevoAbierto] = useState(false);
  const [form] = Form.useForm<ActualizarProductoPayload & { tipoMargen: 'heredado' | 'propio' }>();

  const cargar = useCallback(() => {
    setCargando(true);
    buscarProductos({
      proveedorId,
      categoriaId,
      sinCategoria: sinCategoria || undefined,
      estado: estado === 'TODOS' ? undefined : estado,
      rubro,
    })
      .then(setProductos)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los productos')))
      .finally(() => setCargando(false));
  }, [proveedorId, categoriaId, sinCategoria, estado, rubro]);

  useEffect(cargar, [cargar]);

  useEffect(() => {
    listarProveedores().then(setProveedores).catch(() => undefined);
    listarCategorias().then(setCategorias).catch(() => undefined);
  }, []);

  const filtrados = useMemo(() => {
    const texto = normalizar(busqueda.trim());
    if (!texto) return productos;
    return productos.filter(
      (p) => normalizar(p.nombre).includes(texto) || normalizar(p.nombreProveedor).includes(texto) || p.codigoBarras.includes(texto),
    );
  }, [productos, busqueda]);

  // Los rubros salen de las hojas del Excel del proveedor (ALMACEN, BEBIDAS, ...).
  const [rubros, setRubros] = useState<string[]>([]);
  useEffect(() => {
    buscarProductos({})
      .then((ps) => setRubros([...new Set(ps.map((p) => p.rubro).filter((r): r is string => r != null))].sort()))
      .catch(() => undefined);
  }, []);

  const opcionesCategorias = categorias.filter((c) => c.activo).map((c) => ({ value: c.id, label: c.nombre }));

  function abrirEdicion(p: Producto) {
    setEditando(p);
    setHistorial([]);
    form.setFieldsValue({
      nombre: p.nombre,
      presentacion: p.presentacion,
      unidadesPorBulto: p.unidadesPorBulto,
      categoriaId: p.categoriaId,
      margenPorcentaje: p.margenPorcentaje,
      tipoMargen: p.margenPorcentaje != null ? 'propio' : 'heredado',
      revisado: true, // abrir para editar suele ser "lo chequeé"
      precioPorBulto: p.precioPorBulto,
      costoUnitario: Math.round(p.costoUnitario * 100) / 100,
    });
    historialCostos(p.id).then(setHistorial).catch(() => undefined);
  }

  async function guardar() {
    if (!editando) return;
    const { tipoMargen, ...values } = await form.validateFields();
    setGuardando(true);
    try {
      await actualizarProducto(editando.id, {
        ...values,
        presentacion: values.presentacion || null,
        categoriaId: values.categoriaId ?? null,
        // "Usar el de la categoría": se borra el margen propio y vuelve a heredar.
        margenPorcentaje: tipoMargen === 'propio' ? values.margenPorcentaje ?? null : null,
      });
      message.success('Producto guardado');
      setEditando(null);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el producto'));
    } finally {
      setGuardando(false);
    }
  }

  async function usarNombreProveedor(p: Producto) {
    try {
      await aceptarNombreProveedor(p.id);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo cambiar el nombre'));
    }
  }

  async function marcarRevisados() {
    try {
      const n = await revisarLote(seleccion, categoriaLote);
      message.success(`${n} productos marcados como revisados`);
      setSeleccion([]);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudieron actualizar los productos'));
    }
  }

  const columnas: ColumnsType<Producto> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (nombre: string, p) => (
        <>
          <div>{nombre}</div>
          {p.nombreProveedor !== nombre && (
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              Proveedor: {p.nombreProveedor}{' '}
              <Tooltip title="Usar el nombre del proveedor">
                <Button size="small" type="link" icon={<SwapOutlined />} onClick={() => usarNombreProveedor(p)} />
              </Tooltip>
            </Typography.Text>
          )}
        </>
      ),
    },
    { title: 'Proveedor', dataIndex: 'proveedorNombre' },
    { title: 'Rubro', dataIndex: 'rubro', render: (v) => v ?? '—' },
    { title: 'Código', dataIndex: 'codigoBarras', width: 140 },
    { title: 'Presentación', dataIndex: 'presentacion', render: (v) => v ?? '—' },
    { title: 'U. x bulto', dataIndex: 'unidadesPorBulto', width: 90, align: 'right' },
    {
      title: 'Precio venta',
      dataIndex: 'precioUnitario',
      align: 'right',
      render: (precio: number, p) => (
        <>
          <b>{formatearPesos(precio)}</b>
          <div>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              {p.margenEfectivo}% {ETIQUETA_ORIGEN_MARGEN[p.origenMargen]}
            </Typography.Text>
          </div>
        </>
      ),
    },
    {
      title: 'Último costo',
      dataIndex: 'costoUnitario',
      align: 'right',
      render: formatearPesos,
    },
    { title: 'Categoría', dataIndex: 'categoriaNombre', render: (v) => v ?? <Typography.Text type="secondary">—</Typography.Text> },
    {
      title: 'Estado',
      dataIndex: 'estadoRevision',
      render: (e: EstadoRevision) => (e === 'A_REVISAR' ? <Tag color="orange">A revisar</Tag> : <Tag color="green">Revisado</Tag>),
    },
    { width: 50, render: (_, p) => <Button type="text" icon={<EditOutlined />} onClick={() => abrirEdicion(p)} /> },
  ];

  return (
    <AppLayout>
      <Card title="Productos" extra={
        <Space wrap>
          <Typography.Text type="secondary">{filtrados.length} productos</Typography.Text>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setNuevoAbierto(true)}>Producto nuevo</Button>
        </Space>
      }>
        <Flex gap={12} wrap style={{ marginBottom: 16 }}>
          <Segmented<FiltroEstado>
            value={estado}
            onChange={setEstado}
            options={[
              { value: 'TODOS', label: 'Todos' },
              { value: 'A_REVISAR', label: 'A revisar' },
              { value: 'REVISADO', label: 'Revisados' },
            ]}
          />
          <Select allowClear placeholder="Proveedor" style={{ width: 200 }} value={proveedorId} onChange={setProveedorId}
            options={proveedores.map((p) => ({ value: p.id, label: p.nombre }))} />
          <Select allowClear placeholder="Rubro" style={{ width: 160 }} value={rubro} onChange={setRubro}
            options={rubros.map((r) => ({ value: r, label: r }))} />
          <Select allowClear placeholder="Categoría" style={{ width: 200 }} value={categoriaId} disabled={sinCategoria}
            onChange={setCategoriaId} options={opcionesCategorias} />
          <Checkbox checked={sinCategoria} onChange={(e) => setSinCategoria(e.target.checked)}>Sin categoría</Checkbox>
          <Input allowClear prefix={<SearchOutlined />} placeholder="Buscar por nombre o código" style={{ width: 260 }}
            value={busqueda} onChange={(e) => setBusqueda(e.target.value)} />
        </Flex>

        {seleccion.length > 0 && (
          <Flex gap={12} align="center" style={{ marginBottom: 12 }}>
            <Badge count={seleccion.length} color="blue" />
            <span>seleccionados</span>
            <Select allowClear placeholder="Asignar categoría (opcional)" style={{ width: 240 }} value={categoriaLote}
              onChange={(v) => setCategoriaLote(v ?? null)} options={opcionesCategorias} />
            <Button type="primary" icon={<CheckOutlined />} onClick={marcarRevisados}>Marcar revisados</Button>
          </Flex>
        )}

        <Table
          size="small"
          columns={columnas}
          dataSource={filtrados}
          rowKey="id"
          loading={cargando}
          rowSelection={{ selectedRowKeys: seleccion, onChange: (keys) => setSeleccion(keys as number[]) }}
          pagination={{ pageSize: 50, showSizeChanger: true, pageSizeOptions: [50, 100, 200] }}
        />
      </Card>

      <Modal title="Editar producto" open={editando != null} onCancel={() => setEditando(null)} onOk={guardar}
        confirmLoading={guardando} width={640}>
        {editando && (
          <Typography.Paragraph type="secondary">
            {editando.proveedorNombre} · código {editando.codigoBarras} · nombre del proveedor: {editando.nombreProveedor}
          </Typography.Paragraph>
        )}
        <Form form={form} layout="vertical">
          <Form.Item name="nombre" label="Nombre" rules={[{ required: true, message: 'Ingresá el nombre' }]}>
            <Input />
          </Form.Item>
          <Space size="large">
            <Form.Item name="presentacion" label="Presentación">
              <Input style={{ width: 200 }} />
            </Form.Item>
            <Form.Item name="unidadesPorBulto" label="Unidades por bulto" rules={[{ required: true }]}>
              <InputNumber min={1} precision={0} />
            </Form.Item>
          </Space>
          <Form.Item name="costoUnitario" label="Costo por unidad" rules={[{ required: true, message: 'Poné el costo' }]}
            extra={editando && `Precio de venta hoy: ${formatearPesos(editando.precioUnitario)} por unidad (margen ${editando.margenEfectivo}%). Si cambiás el costo, cambia también el de la lista de esta semana y el del depósito, y el precio se recalcula con el margen.`}>
            <InputNumber min={0.01} precision={2} prefix="$" style={{ width: 200 }} inputMode="decimal" />
          </Form.Item>
          {editando?.precioPorBulto != null && (
            <Form.Item name="precioPorBulto" label="El precio de la lista del proveedor es"
              extra="Si te equivocaste al confirmarlo, corregilo acá: se recalcula el costo de la lista de esta semana y los pedidos pendientes con este producto (mismos bultos, unidades y precio corregidos).">
              <Segmented options={[{ label: 'Por unidad', value: false }, { label: 'Por caja', value: true }]} />
            </Form.Item>
          )}
          <Space size="large">
            <Form.Item name="categoriaId" label="Categoría">
              <Select allowClear style={{ width: 240 }} options={opcionesCategorias} />
            </Form.Item>
          </Space>
          <Form.Item name="tipoMargen" label="Margen">
            <Radio.Group options={[
              { value: 'heredado', label: 'El de la categoría, el proveedor o el general' },
              { value: 'propio', label: 'Propio de este producto' },
            ]} />
          </Form.Item>
          <Form.Item noStyle shouldUpdate={(a, b) => a.tipoMargen !== b.tipoMargen}>
            {({ getFieldValue }) => getFieldValue('tipoMargen') === 'propio' && (
              <Form.Item name="margenPorcentaje" label="Margen propio (%)"
                rules={[{ required: true, message: 'Ingresá el margen' }]}>
                <InputNumber min={0} suffix="%" />
              </Form.Item>
            )}
          </Form.Item>
          <Form.Item name="revisado" label="Revisado" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
        {historial.length > 0 && (
          <>
            <Typography.Title level={5}>Historial de costos</Typography.Title>
            <Table size="small" pagination={false} rowKey="listaId" dataSource={historial}
              columns={[
                { title: 'Lista', dataIndex: 'fechaCarga', render: formatearFecha },
                { title: 'Descripción', dataIndex: 'descripcion' },
                { title: 'U. x bulto', dataIndex: 'unidadesPorBulto' },
                { title: 'Costo unidad', dataIndex: 'costoUnitario', align: 'right', render: formatearPesos },
              ]} />
          </>
        )}
      </Modal>
      <NuevoProductoModal open={nuevoAbierto} onCerrar={() => setNuevoAbierto(false)}
        onCreado={() => { setNuevoAbierto(false); cargar(); }} />
    </AppLayout>
  );
}
