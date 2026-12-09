import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Button, Card, Col, Drawer, Flex, Form, Input, InputNumber, Modal, Radio, Row, Select, Space, Statistic, Switch, Table, Tag,
  Tooltip, Typography, message,
} from 'antd';
import { EditOutlined, HistoryOutlined, IdcardOutlined, PlusOutlined, SearchOutlined } from '@ant-design/icons';
import { ConsumoModal } from '../components/ConsumoModal';
import { NuevoProductoModal } from '../components/NuevoProductoModal';
import type { ColumnsType } from 'antd/es/table';
import { Link } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { useAuth } from '../auth/AuthContext';
import { ajustarStock, listarStock, movimientosDeStock } from '../api/stock';
import { buscarProductos } from '../api/productos';
import { mensajeDeError } from '../api/client';
import type { ItemStock, MovimientoStock, Producto, TipoAjusteStock, TipoMovimientoStock } from '../types';
import { formatearFecha, formatearPesos, normalizar } from '../utils/formato';

const TIPOS: Record<TipoMovimientoStock, { label: string; color: string }> = {
  COMPRA: { label: 'Sobrante de compra', color: 'blue' },
  PEDIDO: { label: 'Pedido', color: 'purple' },
  AJUSTE: { label: 'Ajuste', color: 'orange' },
  CONSUMO: { label: 'Empleado', color: 'magenta' },
  DEVOLUCION: { label: 'Devolución', color: 'cyan' },
};

/** Qué puede ser un ajuste según si entra o sale, y si cuenta como pérdida en los reportes. */
const TIPOS_AJUSTE: Record<TipoAjusteStock, { label: string; ayuda: string; cuenta: boolean }> = {
  PERDIDA: { label: 'Pérdida', ayuda: 'Se rompió, se venció o se perdió', cuenta: true },
  FALTANTE: { label: 'Faltante al contar', ayuda: 'Al contar hay menos de lo que dice el sistema', cuenta: true },
  SOBRANTE: { label: 'Sobrante al contar', ayuda: 'Al contar hay más de lo que dice el sistema', cuenta: true },
  STOCK_INICIAL: { label: 'Ya estaba en el depósito', ayuda: 'Mercadería que había antes de usar el sistema', cuenta: false },
  ERROR_CARGA: { label: 'Error de carga', ayuda: 'Corrige algo que se anotó mal', cuenta: false },
};
const AJUSTES_QUE_SALEN: TipoAjusteStock[] = ['PERDIDA', 'FALTANTE', 'ERROR_CARGA'];
const AJUSTES_QUE_ENTRAN: TipoAjusteStock[] = ['STOCK_INICIAL', 'SOBRANTE', 'ERROR_CARGA'];

/** "14 u. (1 bulto + 2 u.)" */
function enBultos(cantidad: number, porBulto: number) {
  const bultos = Math.floor(cantidad / porBulto);
  const sueltas = cantidad % porBulto;
  if (bultos === 0) return `${cantidad} u.`;
  return `${cantidad} u. (${bultos} ${bultos === 1 ? 'bulto' : 'bultos'}${sueltas ? ` + ${sueltas} u.` : ''})`;
}

interface Ajuste {
  productoId: number;
  nombre: string;
  hay: number;
  tipo?: TipoAjusteStock;
}

export function StockPage() {
  const [stock, setStock] = useState<ItemStock[]>([]);
  const [cargando, setCargando] = useState(true);
  const [busqueda, setBusqueda] = useState('');
  const [verAgotados, setVerAgotados] = useState(false);

  const [ajuste, setAjuste] = useState<Ajuste | null>(null);
  const [sacando, setSacando] = useState<ItemStock | null>(null);
  // Costos y cargar productos a mano: solo el dueño (el depósito ve cantidades y precio de venta).
  const esDueno = useAuth().hasRole('DUENO');
  const [form] = Form.useForm<{ sentido: 'ENTRA' | 'SALE'; tipo: TipoAjusteStock; cantidad: number; motivo: string }>();
  const sentido = Form.useWatch('sentido', form);
  const tipoElegido = Form.useWatch('tipo', form);
  const [guardando, setGuardando] = useState(false);

  const [nuevoAbierto, setNuevoAbierto] = useState(false);
  const [altaAbierta, setAltaAbierta] = useState(false);
  const [productos, setProductos] = useState<Producto[]>([]);

  const [historial, setHistorial] = useState<{ item: ItemStock; movimientos: MovimientoStock[] } | null>(null);

  const cargar = useCallback(() => {
    setCargando(true);
    listarStock()
      .then(setStock)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar el stock')))
      .finally(() => setCargando(false));
  }, []);
  useEffect(cargar, [cargar]);

  const filas = useMemo(() => {
    const texto = normalizar(busqueda.trim());
    const palabras = texto.split(/\s+/);
    return stock.filter((s) => {
      if (!verAgotados && s.cantidad === 0) return false;
      const nombre = normalizar(`${s.nombre} ${s.presentacion ?? ''} ${s.proveedorNombre}`);
      return !texto || s.codigoBarras.includes(texto) || palabras.every((p) => nombre.includes(p));
    });
  }, [stock, busqueda, verAgotados]);

  const conStock = stock.filter((s) => s.cantidad > 0);
  const unidades = conStock.reduce((t, s) => t + s.cantidad, 0);
  const valorCosto = conStock.reduce((t, s) => t + (s.valorCosto ?? 0), 0);
  const valorVenta = conStock.reduce((t, s) => t + s.cantidad * s.precioUnitario, 0);

  function abrirAjuste(a: Ajuste) {
    setAjuste(a);
    const entra = a.tipo ? AJUSTES_QUE_ENTRAN.includes(a.tipo) : a.hay === 0;
    form.setFieldsValue({ sentido: entra ? 'ENTRA' : 'SALE', tipo: a.tipo, cantidad: undefined, motivo: '' });
  }

  async function guardarAjuste() {
    if (!ajuste) return;
    const v = await form.validateFields();
    setGuardando(true);
    try {
      await ajustarStock(ajuste.productoId, v.sentido === 'SALE' ? -v.cantidad : v.cantidad, v.tipo, v.motivo);
      message.success('Stock actualizado');
      setAjuste(null);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo ajustar el stock'));
    } finally {
      setGuardando(false);
    }
  }

  function abrirNuevo() {
    setNuevoAbierto(true);
    if (productos.length === 0) {
      buscarProductos({}).then(setProductos).catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los productos')));
    }
  }

  async function verHistorial(item: ItemStock) {
    try {
      setHistorial({ item, movimientos: await movimientosDeStock(item.productoId) });
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo cargar el historial'));
    }
  }

  const columnas: ColumnsType<ItemStock> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (n: string, s) => (
        <>
          <div>{n} {s.enListaDeLaSemana && <Tag color="green">En la lista de la semana</Tag>}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[s.presentacion, s.proveedorNombre, `bulto x ${s.unidadesPorBulto}`, s.codigoBarras].filter(Boolean).join(' · ')}
          </Typography.Text>
        </>
      ),
    },
    {
      title: 'Hay',
      dataIndex: 'cantidad',
      align: 'right',
      sorter: (a, b) => a.cantidad - b.cantidad,
      render: (c: number, s) => (c === 0 ? <Tag>Agotado</Tag> : <b>{enBultos(c, s.unidadesPorBulto)}</b>),
    },
    ...(esDueno ? [
      { title: 'Costo unidad', dataIndex: 'costoUnitario', align: 'right' as const, render: (c: number) => formatearPesos(c) },
      { title: 'Valor a costo', dataIndex: 'valorCosto', align: 'right' as const, render: (c: number) => formatearPesos(c) },
      { title: 'Precio venta unidad', dataIndex: 'precioUnitario', align: 'right' as const, render: formatearPesos },
    ] : []),
    { title: 'Último movimiento', dataIndex: 'actualizado', render: formatearFecha },
    {
      width: 130,
      render: (_, s) => (
        <Space size={0}>
          <Tooltip title="Ajustar (conteo, rotura)">
            <Button type="text" icon={<EditOutlined />}
              onClick={() => abrirAjuste({ productoId: s.productoId, nombre: s.nombre, hay: s.cantidad })} />
          </Tooltip>
          {s.cantidad > 0 && (
            <Tooltip title="Lo sacó un empleado">
              <Button type="text" icon={<IdcardOutlined />} onClick={() => setSacando(s)} />
            </Tooltip>
          )}
          <Tooltip title="Historial">
            <Button type="text" icon={<HistoryOutlined />} onClick={() => verHistorial(s)} />
          </Tooltip>
        </Space>
      ),
    },
  ];

  const columnasMovimientos: ColumnsType<MovimientoStock> = [
    { title: 'Fecha', dataIndex: 'fecha', render: formatearFecha },
    { title: 'Tipo', dataIndex: 'tipo', render: (t: TipoMovimientoStock, m) => (
      <>
        <Tag color={TIPOS[t].color}>{TIPOS[t].label}</Tag>
        {m.tipoAjuste && <div><Typography.Text type="secondary" style={{ fontSize: 12 }}>{TIPOS_AJUSTE[m.tipoAjuste].label}</Typography.Text></div>}
      </>
    ) },
    {
      title: 'Cantidad',
      dataIndex: 'cantidad',
      align: 'right',
      render: (c: number) => <Typography.Text type={c > 0 ? 'success' : 'danger'}>{c > 0 ? `+${c}` : c}</Typography.Text>,
    },
    { title: 'Queda', dataIndex: 'saldo', align: 'right' },
    {
      title: 'Detalle',
      render: (_, m) => (
        <>
          {m.pedidoId ? <Link to={`/pedidos/${m.pedidoId}`}>Pedido N° {m.pedidoId}</Link>
            : m.compraId ? (esDueno ? <Link to={`/compras/${m.compraId}`}>Compra N° {m.compraId}</Link> : `Sobrante de la compra N° ${m.compraId}`)
              : m.motivo}
          {m.usuarioNombre && <Typography.Text type="secondary"> · {m.usuarioNombre}</Typography.Text>}
        </>
      ),
    },
  ];

  return (
    <AppLayout>
      <Card
        title="Stock del depósito"
        extra={esDueno && <Button icon={<PlusOutlined />} onClick={abrirNuevo}>Cargar producto</Button>}
      >
        <Typography.Paragraph type="secondary">
          {esDueno
            ? <>Lo que sobra de las compras (al confirmar la compra, los bultos enteros menos lo pedido) queda acá y se vende
              desde la sección "Stock del depósito" al tomar un pedido. Si el producto viene en la lista de la semana, se vende
              a ese precio; si no, al costo con que entró más el margen.</>
            : <>Lo que hay guardado en el depósito. Si al contar no coincide, o algo se rompió, usá Ajustar; si un compañero
              se lleva algo, anotalo con el botón del empleado.</>}
        </Typography.Paragraph>
        <Row gutter={16} style={{ marginBottom: 16 }}>
          <Col xs={12} md={6}><Statistic title="Productos con stock" value={conStock.length} /></Col>
          <Col xs={12} md={6}><Statistic title="Unidades" value={unidades} /></Col>
          {esDueno && <Col xs={12} md={6}><Statistic title="Valor a costo" value={formatearPesos(valorCosto)} /></Col>}
          {esDueno && <Col xs={12} md={6}><Statistic title="Valor a precio de venta" value={formatearPesos(valorVenta)} /></Col>}
        </Row>
        <Flex gap={12} wrap align="center" style={{ marginBottom: 16 }}>
          <Input allowClear prefix={<SearchOutlined />} placeholder="Buscar por nombre, presentación, proveedor o código"
            style={{ width: 380 }} value={busqueda} onChange={(e) => setBusqueda(e.target.value)} />
          <Space>
            <Switch checked={verAgotados} onChange={setVerAgotados} />
            <Typography.Text>Ver agotados</Typography.Text>
          </Space>
        </Flex>
        <Table columns={columnas} dataSource={filas} rowKey="productoId" loading={cargando} pagination={{ pageSize: 50 }}
          locale={{ emptyText: 'No hay nada en el depósito' }} />
      </Card>

      <Modal open={ajuste != null} title={ajuste ? `Ajustar stock: ${ajuste.nombre}` : undefined}
        okText="Guardar" cancelText="Volver" confirmLoading={guardando} onOk={guardarAjuste} onCancel={() => setAjuste(null)}
        destroyOnHidden>
        {ajuste && <Typography.Paragraph>Hay {ajuste.hay} u. en el depósito.</Typography.Paragraph>}
        <Form form={form} layout="vertical">
          <Form.Item name="sentido" label="Movimiento">
            <Radio.Group optionType="button" buttonStyle="solid" onChange={() => form.setFieldValue('tipo', undefined)} options={[
              { value: 'ENTRA', label: 'Entra al depósito' },
              { value: 'SALE', label: 'Sale del depósito' },
            ]} />
          </Form.Item>
          <Form.Item name="tipo" label="¿Qué fue?" rules={[{ required: true, message: 'Elegí qué fue el ajuste' }]}
            extra={esDueno && tipoElegido && (TIPOS_AJUSTE[tipoElegido].cuenta
              ? 'Se valúa al costo y cuenta en Reportes como "Pérdidas de mercadería"'
                + (tipoElegido === 'SOBRANTE' ? ' (en negativo: descuenta pérdidas).' : '.')
              : 'Solo corrige la cantidad: no cuenta como pérdida ni ganancia.')}>
            <Radio.Group style={{ display: 'flex', flexDirection: 'column', gap: 6 }}
              options={(sentido === 'ENTRA' ? AJUSTES_QUE_ENTRAN : AJUSTES_QUE_SALEN).map((t) => ({
                value: t,
                label: <span>{TIPOS_AJUSTE[t].label} <Typography.Text type="secondary" style={{ fontSize: 12 }}>· {TIPOS_AJUSTE[t].ayuda}</Typography.Text></span>,
              }))} />
          </Form.Item>
          <Form.Item name="cantidad" label="Unidades" rules={[{ required: true, message: 'Indicá las unidades' }]}>
            <InputNumber min={1} precision={0} style={{ width: 160 }} />
          </Form.Item>
          <Form.Item name="motivo" label="Motivo" rules={[{ required: true, whitespace: true, message: 'Indicá el motivo' }]}>
            <Input maxLength={300} placeholder="Ej: se cayó una caja, conteo del lunes, ya estaba en el depósito" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal open={nuevoAbierto} title="Cargar un producto al depósito" footer={null} onCancel={() => setNuevoAbierto(false)}>
        <Typography.Paragraph type="secondary">
          Para mercadería que ya estaba en el depósito. Entra con el costo de su última lista. Si el producto no está,
          dalo de alta con <b>Producto nuevo</b>.
        </Typography.Paragraph>
        <Select showSearch style={{ width: '100%' }} placeholder="Buscar producto" loading={productos.length === 0}
          filterOption={(input, o) => normalizar(String(o?.label ?? '')).includes(normalizar(input))}
          options={productos.map((p) => ({
            value: p.id,
            label: `${p.nombre}${p.presentacion ? ` ${p.presentacion}` : ''} · ${p.proveedorNombre} · ${p.codigoBarras}`,
          }))}
          onChange={(id: number) => {
            const p = productos.find((x) => x.id === id);
            if (!p) return;
            setNuevoAbierto(false);
            abrirAjuste({ productoId: p.id, nombre: p.nombre, hay: stock.find((s) => s.productoId === id)?.cantidad ?? 0, tipo: 'STOCK_INICIAL' });
          }} />
        <Button icon={<PlusOutlined />} style={{ marginTop: 12 }} onClick={() => { setNuevoAbierto(false); setAltaAbierta(true); }}>
          Producto nuevo
        </Button>
      </Modal>

      <Drawer open={historial != null} size="large" title={historial ? `Historial: ${historial.item.nombre}` : undefined}
        onClose={() => setHistorial(null)}>
        {historial && (
          <Table size="small" columns={columnasMovimientos} dataSource={historial.movimientos} rowKey="id" pagination={false} />
        )}
      </Drawer>
      <NuevoProductoModal open={altaAbierta} onCerrar={() => setAltaAbierta(false)}
        onCreado={(p) => {
          setAltaAbierta(false);
          setProductos((ps) => [...ps, p]);
          abrirAjuste({ productoId: p.id, nombre: p.nombre, hay: 0, tipo: 'STOCK_INICIAL' });
        }} />
      <ConsumoModal open={sacando != null} producto={sacando ?? undefined} onCerrar={() => setSacando(null)}
        onRegistrado={() => { setSacando(null); cargar(); }} />
    </AppLayout>
  );
}
