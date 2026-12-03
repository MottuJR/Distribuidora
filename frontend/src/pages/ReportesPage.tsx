import { useEffect, useMemo, useState, type ReactNode } from 'react';
import {
  Alert, Card, Col, DatePicker, Empty, Flex, Row, Segmented, Spin, Statistic, Table, Tabs, Tag, Tooltip as AntTooltip,
  Typography, message,
} from 'antd';
import { ArrowDownOutlined, ArrowUpOutlined, InfoCircleOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import dayjs, { type Dayjs } from 'dayjs';
import {
  Bar, BarChart, CartesianGrid, Cell, ComposedChart, Legend, Line, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts';
import { AppLayout } from '../layout/AppLayout';
import { obtenerReporte, type Agrupacion, type Grupo, type ProductoVendido, type Reporte } from '../api/reportes';
import { mensajeDeError } from '../api/client';
import { ItemMovil } from '../components/ItemMovil';
import { useEsCelular } from '../hooks/useEsCelular';
import { formatearPesos } from '../utils/formato';

const COLOR = { vendido: '#1677ff', costo: '#bfbfbf', ganancia: '#52c41a', cobrado: '#fa8c16', gastos: '#ff4d4f', neto: '#237804' };

type Vista = 'bruta' | 'neto' | 'gastos';
const VISTAS: { value: Vista; label: string }[] = [
  { value: 'bruta', label: 'Ganancia de ventas' },
  { value: 'neto', label: 'Con gastos (neto)' },
  { value: 'gastos', label: 'Solo gastos' },
];
const PALETA = ['#1677ff', '#52c41a', '#fa8c16', '#722ed1', '#13c2c2', '#eb2f96', '#faad14', '#2f54eb', '#a0d911', '#8c8c8c'];

/** $1,2M / $350k, para los ejes. */
function pesosCortos(v: number) {
  if (Math.abs(v) >= 1_000_000) return `${(v / 1_000_000).toFixed(1).replace('.', ',')}M`;
  if (Math.abs(v) >= 1_000) return `${Math.round(v / 1_000)}k`;
  return `${Math.round(v)}`;
}

const pct = (parte: number, total: number) => (total > 0 ? `${((parte / total) * 100).toFixed(1)} %` : '—');

const PERIODOS: { label: string; rango: () => [Dayjs, Dayjs]; agrupacion: Agrupacion }[] = [
  { label: 'Esta semana', rango: () => [dayjs().startOf('week').add(1, 'day'), dayjs()], agrupacion: 'DIA' },
  { label: '4 semanas', rango: () => [dayjs().subtract(27, 'day'), dayjs()], agrupacion: 'SEMANA' },
  { label: 'Este mes', rango: () => [dayjs().startOf('month'), dayjs()], agrupacion: 'SEMANA' },
  { label: '3 meses', rango: () => [dayjs().subtract(3, 'month'), dayjs()], agrupacion: 'SEMANA' },
  { label: 'Este año', rango: () => [dayjs().startOf('year'), dayjs()], agrupacion: 'MES' },
];

type Metrica = 'vendido' | 'ganancia' | 'unidades' | 'clientes';
const METRICAS: { value: Metrica; label: string }[] = [
  { value: 'vendido', label: 'Más vendidos ($)' },
  { value: 'ganancia', label: 'Más ganancia' },
  { value: 'unidades', label: 'Más unidades' },
  { value: 'clientes', label: 'Más clientes' },
];

function Seccion({ titulo, ayuda, children }: { titulo: string; ayuda?: string; children: ReactNode }) {
  return (
    <Card size="small" title={<>{titulo} {ayuda && <AntTooltip title={ayuda}><InfoCircleOutlined style={{ color: '#8c8c8c' }} /></AntTooltip>}</>}
      style={{ height: '100%' }}>
      {children}
    </Card>
  );
}

export function ReportesPage() {
  const esCelular = useEsCelular();
  const [periodo, setPeriodo] = useState('4 semanas');
  const [rango, setRango] = useState<[Dayjs, Dayjs]>(PERIODOS[1].rango());
  const [agrupacion, setAgrupacion] = useState<Agrupacion>('SEMANA');
  const [reporte, setReporte] = useState<Reporte | null>(null);
  const [cargando, setCargando] = useState(true);
  const [metrica, setMetrica] = useState<Metrica>('vendido');
  const [vista, setVista] = useState<Vista>('neto');

  useEffect(() => {
    let vigente = true;
    setCargando(true);
    obtenerReporte(rango[0].format('YYYY-MM-DD'), rango[1].format('YYYY-MM-DD'), agrupacion)
      .then((r) => vigente && setReporte(r))
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar el reporte')))
      .finally(() => vigente && setCargando(false));
    return () => { vigente = false; };
  }, [rango, agrupacion]);

  function elegirPeriodo(label: string) {
    const p = PERIODOS.find((x) => x.label === label);
    if (!p) return;
    setPeriodo(label);
    setRango(p.rango());
    setAgrupacion(p.agrupacion);
  }

  const etiquetaPeriodo = (inicio: string) => {
    const d = dayjs(inicio);
    if (agrupacion === 'MES') return d.format('MMM YY');
    if (agrupacion === 'SEMANA') return `Sem ${d.format('DD/MM')}`;
    return d.format('dd DD/MM');
  };

  const serie = useMemo(() => (reporte?.serie ?? []).map((p) => ({ ...p, etiqueta: etiquetaPeriodo(p.inicio) })),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [reporte]);

  const ranking = useMemo(() => {
    const ps = [...(reporte?.productos ?? [])];
    ps.sort((a, b) => b[metrica] - a[metrica]);
    return ps;
  }, [reporte, metrica]);

  const alto = esCelular ? 240 : 320;

  if (!reporte) {
    return <AppLayout>{cargando ? <Spin /> : <Empty />}</AppLayout>;
  }
  const t = reporte.totales;

  // --- Qué conviene ---
  const semanasDelPeriodo = Math.max(1, Math.ceil((rango[1].diff(rango[0], 'day') + 1) / 7));
  const deTodasLasSemanas = reporte.productos
    .filter((p) => semanasDelPeriodo >= 2 && p.semanas >= Math.max(2, Math.ceil(semanasDelPeriodo * 0.75)))
    .sort((a, b) => b.unidades - a.unidades);
  const masGananciaPorUnidad = [...reporte.productos]
    .filter((p) => p.unidades > 0 && p.ganancia > 0 && p.pedidos >= 2)
    .sort((a, b) => b.ganancia / b.unidades - a.ganancia / a.unidades);
  const bajaron = reporte.cambiosDeCosto.filter((c) => c.variacionPorcentaje < 0)
    .sort((a, b) => b.unidadesVendidas - a.unidadesVendidas || a.variacionPorcentaje - b.variacionPorcentaje);
  const subieron = reporte.cambiosDeCosto.filter((c) => c.variacionPorcentaje > 0)
    .sort((a, b) => b.unidadesVendidas - a.unidadesVendidas || b.variacionPorcentaje - a.variacionPorcentaje);

  const lista = <T,>(items: T[], render: (i: T) => ReactNode, vacio: string, max = 8) =>
    items.length === 0 ? <Typography.Text type="secondary">{vacio}</Typography.Text> : <>{items.slice(0, max).map(render)}</>;

  const detalleProducto = (p: ProductoVendido) => [p.presentacion, p.proveedor].filter(Boolean).join(' · ');

  const barrasGrupo = (grupos: Grupo[], conGanancia = true) => (
    grupos.length === 0 ? <Empty description="Sin datos en el período" /> : (
      <ResponsiveContainer width="100%" height={Math.max(160, grupos.length * 34 + 40)}>
        <BarChart data={grupos} layout="vertical" margin={{ left: 8, right: 16 }}>
          <CartesianGrid strokeDasharray="3 3" horizontal={false} />
          <XAxis type="number" tickFormatter={pesosCortos} />
          <YAxis type="category" dataKey="nombre" width={esCelular ? 100 : 160} tick={{ fontSize: 12 }} />
          <Tooltip formatter={(v) => formatearPesos(Number(v))} />
          <Legend />
          <Bar dataKey="vendido" name={conGanancia ? 'Vendido' : 'Cobrado'} fill={conGanancia ? COLOR.vendido : COLOR.cobrado} />
          {conGanancia && <Bar dataKey="ganancia" name="Ganancia" fill={COLOR.ganancia} />}
        </BarChart>
      </ResponsiveContainer>
    )
  );

  const columnasProductos: ColumnsType<ProductoVendido> = [
    { title: 'Producto', dataIndex: 'nombre', render: (n: string, p) => <><div>{n}</div><Typography.Text type="secondary" style={{ fontSize: 12 }}>{detalleProducto(p)}</Typography.Text></> },
    { title: 'Categoría', dataIndex: 'categoria', render: (c) => c ?? '—' },
    { title: 'Unidades', dataIndex: 'unidades', align: 'right', sorter: (a, b) => a.unidades - b.unidades },
    { title: 'Vendido', dataIndex: 'vendido', align: 'right', render: formatearPesos, sorter: (a, b) => a.vendido - b.vendido },
    { title: 'Costo', dataIndex: 'costo', align: 'right', render: formatearPesos },
    { title: 'Ganancia', dataIndex: 'ganancia', align: 'right', render: (g: number) => <Typography.Text type="success">{formatearPesos(g)}</Typography.Text>, sorter: (a, b) => a.ganancia - b.ganancia },
    { title: 'Margen', align: 'right', render: (_, p) => pct(p.ganancia, p.costo) },
    { title: 'Pedidos', dataIndex: 'pedidos', align: 'right', sorter: (a, b) => a.pedidos - b.pedidos },
    { title: 'Clientes', dataIndex: 'clientes', align: 'right', sorter: (a, b) => a.clientes - b.clientes },
  ];

  const valorMetrica = (p: ProductoVendido) =>
    metrica === 'unidades' ? `${p.unidades} u.` : metrica === 'clientes' ? `${p.clientes} clientes` : formatearPesos(p[metrica]);

  const tabs = [
    {
      key: 'dinero',
      label: 'Dinero',
      children: (
        <Row gutter={[16, 16]}>
          <Col xs={24} xl={16}>
            <Seccion titulo="Cuánto se ganó" ayuda="Ventas = pedidos no cancelados, por fecha en que se tomaron. Costo = lo que se paga al proveedor. Neto = ganancia de ventas − gastos.">
              <Segmented block={esCelular} options={VISTAS} value={vista} onChange={(v) => setVista(v as Vista)} style={{ marginBottom: 12 }} />
              <ResponsiveContainer width="100%" height={alto}>
                <ComposedChart data={serie} margin={{ left: 8, right: 8 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} />
                  <XAxis dataKey="etiqueta" tick={{ fontSize: 12 }} />
                  <YAxis tickFormatter={pesosCortos} width={esCelular ? 56 : 72} tick={{ fontSize: 12 }} />
                  <Tooltip formatter={(v) => formatearPesos(Number(v))} />
                  <Legend />
                  {vista === 'bruta' && <Bar dataKey="costo" name="Costo" stackId="v" fill={COLOR.costo} />}
                  {vista === 'bruta' && <Bar dataKey="ganancia" name="Ganancia" stackId="v" fill={COLOR.ganancia} />}
                  {vista === 'bruta' && <Line dataKey="cobrado" name="Cobrado" stroke={COLOR.cobrado} strokeWidth={2} dot />}
                  {vista === 'neto' && <Bar dataKey="ganancia" name="Ganancia de ventas" fill={COLOR.ganancia} />}
                  {vista !== 'bruta' && <Bar dataKey="gastos" name="Gastos" fill={COLOR.gastos} />}
                  {vista === 'neto' && <Line dataKey="neto" name="Neto" stroke={COLOR.neto} strokeWidth={3} dot />}
                </ComposedChart>
              </ResponsiveContainer>
            </Seccion>
          </Col>
          <Col xs={24} xl={8}>
            <Seccion titulo="Cómo se cobró" ayuda="Efectivo y transferencias por cuenta, cobros no anulados del período.">
              {reporte.cobrosPorDestino.length === 0 ? <Empty description="Sin cobros en el período" /> : (
                <ResponsiveContainer width="100%" height={alto}>
                  <PieChart>
                    <Pie data={reporte.cobrosPorDestino} dataKey="vendido" nameKey="nombre" innerRadius="45%" outerRadius="75%"
                      label={(e) => pct(Number(e.value), t.cobrado)}>
                      {reporte.cobrosPorDestino.map((_, i) => <Cell key={i} fill={PALETA[i % PALETA.length]} />)}
                    </Pie>
                    <Tooltip formatter={(v) => formatearPesos(Number(v))} />
                    <Legend />
                  </PieChart>
                </ResponsiveContainer>
              )}
            </Seccion>
          </Col>
          <Col xs={24} lg={12}>
            <Seccion titulo="Gastos por categoría" ayuda="Gastos no anulados del período (se cargan en Gastos).">
              {reporte.gastosPorCategoria.length === 0 ? <Empty description="Sin gastos en el período" /> : (
                <ResponsiveContainer width="100%" height={alto}>
                  <PieChart>
                    <Pie data={reporte.gastosPorCategoria} dataKey="vendido" nameKey="nombre" innerRadius="45%" outerRadius="75%"
                      label={(e) => pct(Number(e.value), t.gastos)}>
                      {reporte.gastosPorCategoria.map((_, i) => <Cell key={i} fill={PALETA[(i + 2) % PALETA.length]} />)}
                    </Pie>
                    <Tooltip formatter={(v) => formatearPesos(Number(v))} />
                    <Legend />
                  </PieChart>
                </ResponsiveContainer>
              )}
            </Seccion>
          </Col>
          <Col xs={24} lg={12}>
            <Seccion titulo="Resultado del período">
              <Flex vertical gap={8} style={{ fontSize: 16 }}>
                {[
                  ['Vendido', t.vendido, undefined],
                  ['− Costo de la mercadería', -t.costo, undefined],
                  ['= Ganancia de ventas', t.ganancia, COLOR.ganancia],
                  ['− Gastos', -t.gastos, COLOR.gastos],
                ].map(([label, valor, color]) => (
                  <Flex key={String(label)} justify="space-between">
                    <span>{label}</span><span style={{ color: color as string | undefined }}>{formatearPesos(valor as number)}</span>
                  </Flex>
                ))}
                <Flex justify="space-between" style={{ borderTop: '2px solid var(--ant-color-border-secondary, #f0f0f0)', paddingTop: 8, fontWeight: 600, fontSize: 18 }}>
                  <span>= Ganancia neta</span>
                  <span style={{ color: t.neto >= 0 ? COLOR.neto : COLOR.gastos }}>{formatearPesos(t.neto)}</span>
                </Flex>
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                  Cobrado en el período: {formatearPesos(t.cobrado)} (lo vendido y no cobrado queda en cuenta corriente).
                </Typography.Text>
              </Flex>
            </Seccion>
          </Col>
          <Col xs={24} lg={12}>
            <Seccion titulo="Por categoría">{barrasGrupo(reporte.categorias)}</Seccion>
          </Col>
          <Col xs={24} lg={12}>
            <Seccion titulo="Por proveedor">{barrasGrupo(reporte.proveedores)}</Seccion>
          </Col>
        </Row>
      ),
    },
    {
      key: 'productos',
      label: 'Productos',
      children: (
        <Flex vertical gap={16}>
          <Seccion titulo="Ranking de productos">
            <Segmented block={esCelular} options={METRICAS} value={metrica} onChange={(v) => setMetrica(v as Metrica)}
              style={{ marginBottom: 12 }} />
            {ranking.length === 0 ? <Empty description="Sin ventas en el período" /> : (
              <ResponsiveContainer width="100%" height={Math.min(10, ranking.length) * 34 + 40}>
                <BarChart data={ranking.slice(0, 10)} layout="vertical" margin={{ left: 8, right: 16 }}>
                  <CartesianGrid strokeDasharray="3 3" horizontal={false} />
                  <XAxis type="number" tickFormatter={metrica === 'vendido' || metrica === 'ganancia' ? pesosCortos : undefined} />
                  <YAxis type="category" dataKey="nombre" width={esCelular ? 110 : 220} tick={{ fontSize: 12 }} />
                  <Tooltip formatter={(v) => (metrica === 'vendido' || metrica === 'ganancia' ? formatearPesos(Number(v)) : v)} />
                  <Bar dataKey={metrica} name={METRICAS.find((m) => m.value === metrica)?.label}
                    fill={metrica === 'ganancia' ? COLOR.ganancia : COLOR.vendido} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </Seccion>
          <Seccion titulo={`Todos los productos vendidos (${reporte.productos.length})`}>
            {esCelular ? lista(ranking, (p) => (
              <ItemMovil key={p.productoId} titulo={p.nombre} detalle={<>{detalleProducto(p)}<br />{p.unidades} u. · ganancia {formatearPesos(p.ganancia)}</>}
                accion={<Typography.Text strong>{valorMetrica(p)}</Typography.Text>} />
            ), 'Sin ventas en el período', 50) : (
              <Table size="small" columns={columnasProductos} dataSource={ranking} rowKey="productoId" pagination={{ pageSize: 20 }} />
            )}
          </Seccion>
        </Flex>
      ),
    },
    {
      key: 'clientes',
      label: 'Clientes y vendedores',
      children: (
        <Row gutter={[16, 16]}>
          <Col xs={24} lg={14}><Seccion titulo="Los que más compran">{barrasGrupo(reporte.clientes)}</Seccion></Col>
          <Col xs={24} lg={10}><Seccion titulo="Por vendedor">{barrasGrupo(reporte.vendedores)}</Seccion></Col>
        </Row>
      ),
    },
    {
      key: 'conviene',
      label: 'Qué conviene',
      children: (
        <Row gutter={[16, 16]}>
          <Col xs={24}>
            <Typography.Title level={5} style={{ marginTop: 0 }}>Para vender (empujar en la calle)</Typography.Title>
          </Col>
          <Col xs={24} lg={8}>
            <Seccion titulo="Dejan más ganancia por unidad" ayuda="Productos vendidos en al menos 2 pedidos, ordenados por cuánto se gana en cada unidad.">
              {lista(masGananciaPorUnidad, (p) => (
                <ItemMovil key={p.productoId} titulo={p.nombre} detalle={`${detalleProducto(p)} · ${p.unidades} u. vendidas`}
                  accion={<Typography.Text type="success" strong>{formatearPesos(p.ganancia / p.unidades)}/u.</Typography.Text>} />
              ), 'Todavía no hay suficientes ventas')}
            </Seccion>
          </Col>
          <Col xs={24} lg={8}>
            <Seccion titulo="Bajaron de costo esta semana" ayuda="Comparado con la lista anterior del mismo proveedor. Salen más baratos: buen momento para ofrecerlos.">
              {lista(bajaron, (c) => (
                <ItemMovil key={c.productoId} titulo={c.nombre}
                  detalle={`${[c.presentacion, c.proveedor].filter(Boolean).join(' · ')} · antes ${formatearPesos(c.costoAnterior)}${c.unidadesVendidas ? ` · ${c.unidadesVendidas} u. vendidas` : ''}`}
                  accion={<Tag color="green" icon={<ArrowDownOutlined />}>{c.variacionPorcentaje}%</Tag>} />
              ), 'Ningún producto bajó respecto de la lista anterior')}
            </Seccion>
          </Col>
          <Col xs={24} lg={8}>
            <Seccion titulo="Plata parada en el depósito" ayuda="Lo que hay en stock, valuado a costo. Lo que no se vendió en el período conviene ofrecerlo primero.">
              {lista(reporte.stock, (s) => (
                <ItemMovil key={s.productoId} titulo={s.nombre}
                  detalle={<>{s.proveedor} · hay {s.cantidad} u. · {s.unidadesVendidas ? `${s.unidadesVendidas} u. vendidas` : <Typography.Text type="warning">no se vendió en el período</Typography.Text>}</>}
                  accion={<Typography.Text strong>{formatearPesos(s.valorCosto)}</Typography.Text>} />
              ), 'El depósito está vacío')}
            </Seccion>
          </Col>
          <Col xs={24}>
            <Typography.Title level={5}>Para comprar</Typography.Title>
          </Col>
          <Col xs={24} lg={8}>
            <Seccion titulo="Se venden todas las semanas" ayuda="Se pidieron en al menos 3 de cada 4 semanas del período: conviene que no falten nunca (y hasta tener algo en el depósito).">
              {semanasDelPeriodo < 2 ? <Typography.Text type="secondary">Elegí un período de 2 semanas o más.</Typography.Text>
                : lista(deTodasLasSemanas, (p) => (
                  <ItemMovil key={p.productoId} titulo={p.nombre} detalle={`${detalleProducto(p)} · ${p.semanas} de ${semanasDelPeriodo} semanas`}
                    accion={<Typography.Text strong>{Math.round(p.unidades / p.semanas)} u./sem</Typography.Text>} />
                ), 'Ninguno se vendió con esa regularidad')}
            </Seccion>
          </Col>
          <Col xs={24} lg={8}>
            <Seccion titulo="Más barato en otro proveedor" ayuda="Lo que vendiste en el período y otro proveedor tiene más barato en su lista de esta semana. El ahorro es sobre las unidades vendidas.">
              {lista(reporte.masBaratoEnOtroProveedor, (m) => (
                <ItemMovil key={m.codigoBarras + m.proveedor} titulo={m.nombre}
                  detalle={`${m.proveedor} ${formatearPesos(m.costo)} → ${m.otroProveedor} ${formatearPesos(m.otroCosto)}`}
                  accion={<Typography.Text type="success" strong>ahorro {formatearPesos(m.ahorroPosible)}</Typography.Text>} />
              ), 'Lo que vendés ya está al mejor costo (o hay un solo proveedor)')}
            </Seccion>
          </Col>
          <Col xs={24} lg={8}>
            <Seccion titulo="Subieron de costo esta semana" ayuda="Comparado con la lista anterior del mismo proveedor. Arriba los que más se venden: avisar a los clientes o buscar otro proveedor.">
              {lista(subieron, (c) => (
                <ItemMovil key={c.productoId} titulo={c.nombre}
                  detalle={`${[c.presentacion, c.proveedor].filter(Boolean).join(' · ')} · antes ${formatearPesos(c.costoAnterior)}${c.unidadesVendidas ? ` · ${c.unidadesVendidas} u. vendidas` : ''}`}
                  accion={<Tag color="red" icon={<ArrowUpOutlined />}>+{c.variacionPorcentaje}%</Tag>} />
              ), 'Ningún producto subió respecto de la lista anterior')}
            </Seccion>
          </Col>
        </Row>
      ),
    },
  ];

  return (
    <AppLayout>
      <Flex vertical gap={16}>
        <Card size="small">
          <Flex gap={12} wrap align="center">
            <Segmented options={PERIODOS.map((p) => p.label)} value={periodo} onChange={(v) => elegirPeriodo(String(v))}
              style={esCelular ? { width: '100%', overflowX: 'auto' } : undefined} />
            <DatePicker.RangePicker value={rango} format="DD/MM/YYYY" allowClear={false}
              onChange={(v) => { if (v && v[0] && v[1]) { setRango([v[0], v[1]]); setPeriodo(''); } }} />
            <Segmented options={[{ value: 'DIA', label: 'Por día' }, { value: 'SEMANA', label: 'Por semana' }, { value: 'MES', label: 'Por mes' }]}
              value={agrupacion} onChange={(v) => setAgrupacion(v as Agrupacion)} />
            {cargando && <Spin size="small" />}
          </Flex>
        </Card>

        <Row gutter={[12, 12]}>
          {[
            { titulo: 'Vendido', valor: formatearPesos(t.vendido), color: COLOR.vendido },
            { titulo: 'Costo', valor: formatearPesos(t.costo) },
            { titulo: `Ganancia (${pct(t.ganancia, t.costo)} s/costo)`, valor: formatearPesos(t.ganancia), color: '#3f8600' },
            { titulo: 'Gastos', valor: formatearPesos(t.gastos), color: COLOR.gastos },
            { titulo: 'Ganancia neta', valor: formatearPesos(t.neto), color: t.neto >= 0 ? COLOR.neto : COLOR.gastos },
            { titulo: 'Cobrado', valor: formatearPesos(t.cobrado), color: COLOR.cobrado },
            { titulo: 'Pedidos', valor: String(t.pedidos) },
            { titulo: 'Ticket promedio', valor: formatearPesos(t.pedidos ? t.vendido / t.pedidos : 0) },
            { titulo: 'Clientes que compraron', valor: String(t.clientes) },
            { titulo: 'Depósito (a costo)', valor: formatearPesos(t.valorStock) },
          ].map((k) => (
            <Col key={k.titulo} xs={12} md={6} xl={4}>
              <Card size="small" style={{ height: '100%' }}>
                <Statistic title={k.titulo} value={k.valor}
                  styles={{ content: { color: k.color, fontSize: esCelular ? 17 : 20 } }} />
              </Card>
            </Col>
          ))}
        </Row>

        {t.pedidos === 0 && (
          <Alert type="info" showIcon title="No hay pedidos en este período. Probá con un período más largo." />
        )}

        <Tabs items={tabs} />
      </Flex>
    </AppLayout>
  );
}
