import { useCallback, useEffect, useState } from 'react';
import {
  Alert, Button, Card, Drawer, Flex, Popconfirm, Select, Space, Statistic, Table, Tabs, Tag, Typography, Upload, message,
} from 'antd';
import { EyeOutlined, StopOutlined, UploadOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { Link } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { listarProveedores } from '../api/proveedores';
import { confirmarLista, itemsDeLista, listarListas, previsualizarLista, retirarLista } from '../api/listas';
import { mensajeDeError } from '../api/client';
import type { FilaPrevia, ItemLista, ListaProveedor, Proveedor, ResultadoImportacion, VistaPreviaLista } from '../types';
import { formatearFecha, formatearPesos } from '../utils/formato';

const columnasPrevia: ColumnsType<FilaPrevia> = [
  { title: 'Hoja', dataIndex: 'rubro', width: 110 },
  { title: 'Fila', dataIndex: 'numeroFila', width: 60 },
  { title: 'Código', dataIndex: 'codigoBarras', width: 140 },
  {
    title: 'Descripción (proveedor)',
    dataIndex: 'descripcion',
    render: (d: string, f) =>
      f.nombreProveedorAnterior && f.nombreProveedorAnterior.toLowerCase() !== d.toLowerCase() ? (
        <>
          <div>{d}</div>
          <Typography.Text type="secondary" delete>{f.nombreProveedorAnterior}</Typography.Text>
        </>
      ) : (
        d
      ),
  },
  { title: 'Nuestro nombre', dataIndex: 'nombreActual', render: (v) => v ?? '—' },
  { title: 'Presentación', dataIndex: 'presentacion', render: (v) => v ?? '—' },
  {
    title: 'U. x bulto',
    dataIndex: 'unidadesPorBulto',
    render: (u: number, f) =>
      f.unidadesPorBultoAnterior != null && f.unidadesPorBultoAnterior !== u ? `${f.unidadesPorBultoAnterior} → ${u}` : u,
  },
  {
    title: 'Costo unidad',
    dataIndex: 'costoUnitario',
    align: 'right',
    render: (c: number, f) => {
      if (f.costoAnterior == null || f.costoAnterior === c) return formatearPesos(c);
      const variacion = ((c - f.costoAnterior) / f.costoAnterior) * 100;
      return (
        <>
          <div>{formatearPesos(c)}</div>
          <Typography.Text type={variacion > 0 ? 'danger' : 'success'} style={{ fontSize: 12 }}>
            antes {formatearPesos(f.costoAnterior)} ({variacion > 0 ? '+' : ''}{variacion.toFixed(1)}%)
          </Typography.Text>
        </>
      );
    },
  },
];

const columnasItems: ColumnsType<ItemLista> = [
  { title: 'Producto', dataIndex: 'nombre' },
  { title: 'Código', dataIndex: 'codigoBarras', width: 150 },
  { title: 'Presentación', dataIndex: 'presentacion', render: (v) => v ?? '—' },
  { title: 'U. x bulto', dataIndex: 'unidadesPorBulto', width: 90 },
  { title: 'Costo unidad', dataIndex: 'costoUnitario', align: 'right', render: formatearPesos },
  { title: 'Costo bulto', dataIndex: 'costoBulto', align: 'right', render: formatearPesos },
];

export function ListasPage() {
  const [proveedores, setProveedores] = useState<Proveedor[]>([]);
  const [listas, setListas] = useState<ListaProveedor[]>([]);
  const [cargandoListas, setCargandoListas] = useState(true);

  const [proveedorId, setProveedorId] = useState<number>();
  const [archivo, setArchivo] = useState<File | null>(null);
  const [previa, setPrevia] = useState<VistaPreviaLista | null>(null);
  const [procesando, setProcesando] = useState(false);
  const [resultado, setResultado] = useState<ResultadoImportacion | null>(null);

  const [listaAbierta, setListaAbierta] = useState<ListaProveedor | null>(null);
  const [items, setItems] = useState<ItemLista[]>([]);

  const cargarListas = useCallback(() => {
    listarListas()
      .then(setListas)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar las listas')))
      .finally(() => setCargandoListas(false));
  }, []);

  useEffect(() => {
    listarProveedores()
      .then((ps) => setProveedores(ps.filter((p) => p.activo)))
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los proveedores')));
    cargarListas();
  }, [cargarListas]);

  async function verVistaPrevia() {
    if (!proveedorId || !archivo) return;
    setProcesando(true);
    setResultado(null);
    try {
      setPrevia(await previsualizarLista(proveedorId, archivo));
    } catch (err) {
      setPrevia(null);
      message.error(mensajeDeError(err, 'No se pudo leer la lista'));
    } finally {
      setProcesando(false);
    }
  }

  async function confirmar() {
    if (!proveedorId || !archivo) return;
    setProcesando(true);
    try {
      const r = await confirmarLista(proveedorId, archivo);
      setResultado(r);
      setPrevia(null);
      setArchivo(null);
      message.success(`Lista de ${r.lista.proveedorNombre} cargada`);
      cargarListas();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo importar la lista'));
    } finally {
      setProcesando(false);
    }
  }

  async function retirar(lista: ListaProveedor) {
    try {
      await retirarLista(lista.id);
      message.success('Lista retirada: ya no se ofrece a los clientes');
      cargarListas();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo retirar la lista'));
    }
  }

  function abrirLista(lista: ListaProveedor) {
    setListaAbierta(lista);
    setItems([]);
    itemsDeLista(lista.id)
      .then(setItems)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los productos de la lista')));
  }

  const columnasListas: ColumnsType<ListaProveedor> = [
    { title: 'Proveedor', dataIndex: 'proveedorNombre' },
    { title: 'Cargada', dataIndex: 'fechaCarga', render: formatearFecha },
    { title: 'Archivo', dataIndex: 'nombreArchivo', render: (v) => v ?? '—' },
    { title: 'Cargó', dataIndex: 'usuarioNombre', render: (v) => v ?? '—' },
    { title: 'Productos', dataIndex: 'cantidadItems', align: 'right' },
    {
      title: 'A confirmar',
      dataIndex: 'aConfirmar',
      render: (n: number, l) => (n > 0 ? <Link to={`/listas/${l.id}/confirmar`}><Tag color="orange">{n} a confirmar</Tag></Link> : null),
    },
    {
      title: 'Estado',
      dataIndex: 'estado',
      render: (estado: string, l) =>
        estado === 'VIGENTE' ? (
          <Tag color="green">Vigente</Tag>
        ) : (
          <Tag>Retirada {l.fechaRetiro ? formatearFecha(l.fechaRetiro) : ''}</Tag>
        ),
    },
    {
      width: 120,
      render: (_, l) => (
        <Space>
          <Button type="text" icon={<EyeOutlined />} onClick={() => abrirLista(l)} title="Ver productos" />
          {l.estado === 'VIGENTE' && (
            <Popconfirm
              title="¿Retirar esta lista?"
              description="Deja de ofrecerse a los clientes. No se borra: queda en el historial."
              okText="Retirar"
              cancelText="Cancelar"
              onConfirm={() => retirar(l)}
            >
              <Button type="text" danger icon={<StopOutlined />} title="Retirar" />
            </Popconfirm>
          )}
        </Space>
      ),
    },
  ];

  const pestañas = previa && [
    { key: 'nuevos', label: `Nuevos (${previa.nuevos.length})`, filas: previa.nuevos },
    { key: 'precio', label: `Cambios de precio (${previa.cambiosPrecio.length})`, filas: previa.cambiosPrecio },
    { key: 'nombre', label: `Cambios de nombre (${previa.cambiosNombre.length})`, filas: previa.cambiosNombre },
    { key: 'bulto', label: `Cambios de bulto (${previa.cambiosBulto.length})`, filas: previa.cambiosBulto },
  ];

  return (
    <AppLayout>
      <Flex vertical gap={16}>
        <Card title="Cargar lista de un proveedor">
          <Flex gap={12} wrap align="center">
            <Select
              placeholder="Proveedor"
              style={{ width: 240 }}
              value={proveedorId}
              onChange={(v) => {
                setProveedorId(v);
                setPrevia(null);
              }}
              options={proveedores.map((p) => ({ value: p.id, label: p.nombre }))}
              notFoundContent={<Link to="/proveedores">Primero cargá un proveedor</Link>}
            />
            <Upload
              accept=".xlsx,.xls,.pdf"
              maxCount={1}
              beforeUpload={(f) => {
                setArchivo(f);
                setPrevia(null);
                return false; // no subir solo: se manda al pedir la vista previa
              }}
              onRemove={() => {
                setArchivo(null);
                setPrevia(null);
              }}
              fileList={archivo ? [{ uid: '1', name: archivo.name, status: 'done' }] : []}
            >
              <Button icon={<UploadOutlined />}>Elegir Excel o PDF</Button>
            </Upload>
            <Button type="primary" disabled={!proveedorId || !archivo} loading={procesando && !previa} onClick={verVistaPrevia}>
              Ver vista previa
            </Button>
          </Flex>

          {resultado && (
            <Alert
              style={{ marginTop: 16 }}
              type="success"
              showIcon
              title={`Lista de ${resultado.lista.proveedorNombre} vigente: ${resultado.lista.cantidadItems} productos`}
              description={
                <>
                  {resultado.nuevos} nuevos, {resultado.actualizados} ya conocidos
                  {resultado.errores > 0 && `, ${resultado.errores} filas con error ignoradas`}
                  {resultado.listaRetiradaId && '. La lista anterior quedó retirada'}.
                  {resultado.aConfirmar > 0 && (
                    <>
                      {' '}
                      <Link to={`/listas/${resultado.lista.id}/confirmar`}>
                        Confirmar bulto y precio de {resultado.aConfirmar} productos
                      </Link>{' '}
                      (no se venden hasta confirmarlos).
                    </>
                  )}
                  {resultado.nuevos > 0 && (
                    <>
                      {' '}
                      <Link to="/productos?estado=A_REVISAR">Revisar productos nuevos</Link>
                    </>
                  )}
                </>
              }
            />
          )}
        </Card>

        {previa && pestañas && (
          <Card
            title={`Vista previa — ${previa.proveedorNombre}`}
            extra={
              <Popconfirm
                title="¿Importar esta lista?"
                description={
                  previa.reemplazaListaId
                    ? 'Pasa a ser la lista vigente y la anterior de este proveedor queda retirada.'
                    : 'Pasa a ser la lista vigente de este proveedor.'
                }
                okText="Importar"
                cancelText="Cancelar"
                onConfirm={confirmar}
              >
                <Button type="primary" loading={procesando}>
                  Confirmar e importar
                </Button>
              </Popconfirm>
            }
          >
            <Typography.Paragraph type="secondary">Hojas leídas: {previa.hojasLeidas.join(', ')}</Typography.Paragraph>
            {previa.aConfirmar > 0 && (
              <Alert type="warning" showIcon style={{ marginBottom: 12 }}
                title={`${previa.aConfirmar} productos nuevos: después de importar hay que confirmar cuántas unidades trae la caja y si el precio es por caja o por unidad`}
                description="El sistema lo adivina desde la descripción. Hasta confirmarlos no se ofrecen a los clientes. Los que ya se confirmaron otras semanas usan lo que quedó guardado." />
            )}
            <Flex gap={32} wrap style={{ marginBottom: 16 }}>
              <Statistic title="Productos válidos" value={previa.totalFilas} />
              <Statistic title="Nuevos" value={previa.nuevos.length} />
              <Statistic title="Cambian de precio" value={previa.cambiosPrecio.length} />
              <Statistic title="Sin cambios" value={previa.sinCambios} />
              <Statistic title="Dejan de venir" value={previa.noVienen.length} />
              <Statistic
                title="Filas con error"
                value={previa.errores.length}
                styles={previa.errores.length ? { content: { color: "#cf1322" } } : undefined}
              />
            </Flex>
            <Tabs
              items={[
                ...pestañas.map((p) => ({
                  key: p.key,
                  label: p.label,
                  children: (
                    <Table size="small" columns={columnasPrevia} dataSource={p.filas} rowKey="codigoBarras"
                      pagination={{ pageSize: 50, showSizeChanger: false }} />
                  ),
                })),
                {
                  key: 'ausentes',
                  label: `Dejan de venir (${previa.noVienen.length})`,
                  children: (
                    <Table size="small" rowKey="productoId" dataSource={previa.noVienen} pagination={{ pageSize: 50 }}
                      columns={[{ title: 'Código', dataIndex: 'codigoBarras', width: 150 }, { title: 'Producto', dataIndex: 'nombre' }]} />
                  ),
                },
                {
                  key: 'errores',
                  label: `Errores (${previa.errores.length})`,
                  children: (
                    <Table size="small" rowKey={(e) => e.hoja + e.numeroFila} dataSource={previa.errores} pagination={{ pageSize: 50 }}
                      columns={[{ title: 'Hoja', dataIndex: 'hoja', width: 110 }, { title: 'Fila', dataIndex: 'numeroFila', width: 60 }, { title: 'Problema', dataIndex: 'mensaje' }]} />
                  ),
                },
              ]}
            />
          </Card>
        )}

        <Card title="Listas cargadas">
          <Table columns={columnasListas} dataSource={listas} rowKey="id" loading={cargandoListas} />
        </Card>
      </Flex>

      <Drawer
        size={900}
        open={listaAbierta != null}
        onClose={() => setListaAbierta(null)}
        title={listaAbierta && `${listaAbierta.proveedorNombre} — ${formatearFecha(listaAbierta.fechaCarga)}`}
      >
        <Table size="small" columns={columnasItems} dataSource={items} rowKey="itemId" loading={!items.length}
          pagination={{ pageSize: 100, showSizeChanger: false }} />
      </Drawer>
    </AppLayout>
  );
}
