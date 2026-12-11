import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Alert, Button, Card, Checkbox, Flex, InputNumber, Popconfirm, Select, Space, Spin, Statistic, Table, Tag, Typography, message,
} from 'antd';
import {
  CheckOutlined, DeleteOutlined, DownloadOutlined, EditOutlined, PlusOutlined, RollbackOutlined, SaveOutlined, ThunderboltOutlined,
} from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import {
  actualizarBultos, confirmarCompra, descargarExcelCompra, guardarProductoDeposito, obtenerCompra, quitarProductoDeposito, reabrirPedidos,
} from '../api/compras';
import { buscarProductos } from '../api/productos';
import { NuevoProductoModal } from '../components/NuevoProductoModal';
import { mensajeDeError } from '../api/client';
import type { Compra, ItemCompra, Producto } from '../types';
import { formatearFecha, formatearPesos, normalizar } from '../utils/formato';
import { RecepcionCompra } from '../components/RecepcionCompra';
import { NotasCreditoCompra } from '../components/NotasCreditoCompra';

/** Diferencia entre lo que se compra y lo pedido, con los bultos que está editando el usuario. */
function Diferencia({ valor }: { valor: number }) {
  if (valor === 0) return <Tag color="green">Justo</Tag>;
  return valor > 0 ? <Tag color="gold">Sobran {valor} u.</Tag> : <Tag color="red">Faltan {-valor} u.</Tag>;
}

export function CompraPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [compra, setCompra] = useState<Compra | null>(null);
  const [bultos, setBultos] = useState<Map<number, number>>(new Map());
  const [sueltas, setSueltas] = useState<Map<number, number>>(new Map());
  const [soloDiferencias, setSoloDiferencias] = useState(false);
  const [guardando, setGuardando] = useState(false);

  // Compra para el depósito: productos del proveedor (de sus listas o cargados a mano) y el que se está agregando.
  const [productos, setProductos] = useState<Producto[] | null>(null);
  const [agregando, setAgregando] = useState<{ productoId?: number; bultos: number; unidades: number; costo: number | null }>(
    { bultos: 1, unidades: 0, costo: null });
  const [nuevoAbierto, setNuevoAbierto] = useState(false);

  const aplicar = useCallback((c: Compra) => {
    setCompra(c);
    setBultos(new Map(c.items.map((i) => [i.itemListaId, i.bultos])));
    setSueltas(new Map(c.items.map((i) => [i.itemListaId, i.unidadesSueltas])));
  }, []);

  useEffect(() => {
    obtenerCompra(Number(id)).then(aplicar).catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la compra')));
  }, [id, aplicar]);

  const editable = compra?.estado === 'BORRADOR';
  const deposito = compra?.deposito ?? false;
  const proveedorDeLaCompra = compra?.proveedorId;
  useEffect(() => {
    if (!deposito || !editable || proveedorDeLaCompra == null) return;
    buscarProductos({ proveedorId: proveedorDeLaCompra }).then(setProductos)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los productos')));
  }, [deposito, editable, proveedorDeLaCompra]);
  const bultosDe = (i: ItemCompra) => bultos.get(i.itemListaId) ?? i.bultos;
  const sueltasDe = (i: ItemCompra) => sueltas.get(i.itemListaId) ?? i.unidadesSueltas;
  const compradas = (i: ItemCompra) => bultosDe(i) * i.unidadesPorBulto + sueltasDe(i);
  const diferencia = (i: ItemCompra) => compradas(i) - i.unidadesPedidas;
  const cambios = compra ? compra.items.filter((i) => bultosDe(i) !== i.bultos || sueltasDe(i) !== i.unidadesSueltas) : [];

  const totales = useMemo(() => {
    let b = 0, costo = 0, sobran = 0, faltan = 0;
    for (const i of compra?.items ?? []) {
      const bs = bultos.get(i.itemListaId) ?? i.bultos;
      const u = bs * i.unidadesPorBulto + (sueltas.get(i.itemListaId) ?? i.unidadesSueltas);
      const d = u - i.unidadesPedidas;
      b += bs;
      costo += u * i.costoUnitario;
      if (d > 0) sobran += d;
      if (d < 0) faltan -= d;
    }
    return { b, costo, sobran, faltan };
  }, [compra, bultos, sueltas]);

  async function guardar() {
    if (!compra || cambios.length === 0) return;
    setGuardando(true);
    try {
      aplicar(await actualizarBultos(compra.id, cambios.map((i) => ({ itemListaId: i.itemListaId, bultos: bultosDe(i), unidades: sueltasDe(i) }))));
      message.success('Compra guardada');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar'));
    } finally {
      setGuardando(false);
    }
  }

  function usarSugeridos() {
    if (!compra) return;
    setBultos(new Map(compra.items.map((i) => [i.itemListaId, i.bultosSugeridos])));
    setSueltas(new Map(compra.items.map((i) => [i.itemListaId, i.sueltasSugeridas])));
  }

  async function accion(fn: () => Promise<unknown>, ok: string, despues?: () => void) {
    try {
      await fn();
      message.success(ok);
      despues?.();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo completar la acción'));
    }
  }

  /** Elegir un producto: si ya está en la compra trae lo cargado, si no arranca con 1 bulto y su costo. */
  function elegirProducto(productoId: number, lista = productos) {
    const enCompra = compra?.items.find((i) => i.productoId === productoId);
    const p = lista?.find((x) => x.id === productoId);
    setAgregando(enCompra
      ? { productoId, bultos: enCompra.bultos, unidades: enCompra.unidadesSueltas, costo: enCompra.costoUnitario }
      : { productoId, bultos: 1, unidades: 0, costo: p?.costoUnitario ?? null });
  }

  async function agregarProducto() {
    if (!compra || agregando.productoId == null) return;
    setGuardando(true);
    try {
      aplicar(await guardarProductoDeposito(compra.id, { productoId: agregando.productoId, bultos: agregando.bultos,
        unidades: agregando.unidades, costoUnitario: agregando.costo }));
      setAgregando({ bultos: 1, unidades: 0, costo: null });
      message.success('Producto guardado en la compra');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el producto'));
    } finally {
      setGuardando(false);
    }
  }

  if (!compra) return <AppLayout><Spin /></AppLayout>;

  const filas = soloDiferencias ? compra.items.filter((i) => diferencia(i) !== 0) : compra.items;

  const columnas: ColumnsType<ItemCompra> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (n: string, i) => (
        <>
          <div>{n}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[i.presentacion, i.rubro, `bulto x ${i.unidadesPorBulto}`, i.codigoBarras].filter(Boolean).join(' · ')}
          </Typography.Text>
        </>
      ),
    },
    ...(deposito ? [
      { title: 'Costo u.', align: 'right' as const, render: (_: unknown, i: ItemCompra) => formatearPesos(i.costoUnitario) },
    ] : [
      { title: 'Pedido', dataIndex: 'unidadesPedidas', align: 'right' as const, render: (v: number) => `${v} u.` },
      {
        title: 'Sugerido',
        align: 'right' as const,
        render: (_: unknown, i: ItemCompra) => [i.bultosSugeridos > 0 && `${i.bultosSugeridos} b.`, i.sueltasSugeridas > 0 && `${i.sueltasSugeridas} u.`]
          .filter(Boolean).join(' + ') || '0',
      },
    ]),
    {
      title: 'Bultos a comprar',
      width: 130,
      render: (_, i) =>
        editable ? (
          <InputNumber min={0} precision={0} value={bultosDe(i)} style={{ width: 90 }}
            onChange={(v) => setBultos((m) => new Map(m).set(i.itemListaId, v ?? 0))} />
        ) : (
          <b>{i.bultos}</b>
        ),
    },
    ...(compra.vendeSuelto ? [{
      title: 'Unidades sueltas',
      width: 150,
      render: (_: unknown, i: ItemCompra) =>
        editable ? (
          <Flex vertical gap={2}>
            <InputNumber min={0} precision={0} value={sueltasDe(i)} style={{ width: 90 }}
              onChange={(v) => setSueltas((m) => new Map(m).set(i.itemListaId, v ?? 0))} />
            {i.unidadesPorBulto > 1 && (
              <Button type="link" size="small" style={{ padding: 0, alignSelf: 'flex-start' }}
                onClick={() => setSueltas((m) => new Map(m).set(i.itemListaId, Math.floor(i.unidadesPorBulto / 2)))}>
                Medio bulto ({Math.floor(i.unidadesPorBulto / 2)} u.)
              </Button>
            )}
          </Flex>
        ) : (
          <b>{i.unidadesSueltas}</b>
        ),
    }] : []),
    { title: 'Compra', align: 'right', render: (_, i) => `${compradas(i)} u.` },
    ...(deposito ? [] : [{ title: 'Diferencia', render: (_: unknown, i: ItemCompra) => <Diferencia valor={diferencia(i)} /> }]),
    {
      title: 'Costo',
      align: 'right',
      render: (_, i) => formatearPesos(compradas(i) * i.costoUnitario),
    },
    ...(deposito && editable ? [{
      width: 90,
      render: (_: unknown, i: ItemCompra) => (
        <Space size={0}>
          <Button type="text" icon={<EditOutlined />} aria-label="Cambiar cantidad o costo" title="Cambiar cantidad o costo"
            onClick={() => { elegirProducto(i.productoId); window.scrollTo({ top: 0, behavior: 'smooth' }); }} />
          <Popconfirm title={`¿Sacar ${i.nombre} de la compra?`} okText="Sacar" cancelText="Volver"
            onConfirm={() => accion(() => quitarProductoDeposito(compra.id, i.itemListaId).then(aplicar), 'Producto sacado')}>
            <Button type="text" danger icon={<DeleteOutlined />} aria-label="Sacar de la compra" />
          </Popconfirm>
        </Space>
      ),
    }] : []),
  ];

  return (
    <AppLayout>
      <Flex vertical gap={16}>
        <Card
          title={`Compra N° ${compra.id} — ${compra.proveedorNombre}`}
          extra={
            <Space wrap>
              {compra.estado === 'RECIBIDA' ? (
                <Tag color="blue">Recibida {formatearFecha(compra.fechaRecibida)}</Tag>
              ) : compra.estado === 'CONFIRMADA' ? (
                <Tag color="green">Confirmada {formatearFecha(compra.fechaConfirmada)}</Tag>
              ) : (
                <Tag color="orange">{deposito ? 'Borrador · para el depósito' : 'Borrador · pedidos cerrados'}</Tag>
              )}
              <Button icon={<DownloadOutlined />} disabled={cambios.length > 0}
                title={cambios.length > 0 ? 'Guardá los cambios primero' : undefined}
                onClick={() => descargarExcelCompra(compra.id).catch((err) => message.error(mensajeDeError(err, 'No se pudo generar el Excel')))}>
                Excel para el proveedor
              </Button>
            </Space>
          }
        >
          <Flex gap={40} wrap style={{ marginBottom: 12 }}>
            <Statistic title="Bultos" value={totales.b} />
            <Statistic title="Costo estimado" value={formatearPesos(totales.costo)} />
            {deposito ? (
              <Statistic title="Unidades (van todas al depósito)" value={`${totales.sobran} u.`} />
            ) : (
              <>
                <Statistic title="Sobran (van a stock)" value={`${totales.sobran} u.`} />
                <Statistic title="Faltan (bajar pedidos)" value={`${totales.faltan} u.`}
                  styles={totales.faltan ? { content: { color: '#cf1322' } } : undefined} />
              </>
            )}
          </Flex>
          {deposito && (
            <Alert type="info" showIcon style={{ marginBottom: 12 }}
              title="Compra para el depósito: productos que no vienen en la lista de la semana. Cuando llega la mercadería, todo entra al stock." />
          )}
          {!compra.tieneExcelOriginal && (
            <Alert type="info" showIcon style={{ marginBottom: 12 }}
              title="Este proveedor no tiene un Excel para completar: se genera una planilla de pedido (precio por unidad, bultos, unidades sueltas y total)." />
          )}
          {compra.vendeSuelto && editable && !deposito && (
            <Alert type="info" showIcon style={{ marginBottom: 12 }}
              title={`${compra.proveedorNombre} vende por unidad: se sugiere exactamente lo que pidieron los clientes. Podés subir a medio bulto o bulto entero.`} />
          )}
          {editable && (
            <Flex gap={8} wrap>
              <Button type="primary" icon={<SaveOutlined />} disabled={cambios.length === 0} loading={guardando} onClick={guardar}>
                Guardar cambios {cambios.length > 0 && `(${cambios.length})`}
              </Button>
              {!deposito && <Button icon={<ThunderboltOutlined />} onClick={usarSugeridos}>Usar los sugeridos</Button>}
              <Popconfirm title="¿Confirmar la compra?" description="Ya se le pasó el pedido al proveedor. Después no se puede editar."
                okText="Confirmar" cancelText="Volver" disabled={cambios.length > 0}
                onConfirm={() => accion(() => confirmarCompra(compra.id).then(aplicar), 'Compra confirmada')}>
                <Button icon={<CheckOutlined />} disabled={cambios.length > 0}>Confirmar compra</Button>
              </Popconfirm>
              {deposito ? (
                <Popconfirm title="¿Descartar esta compra?" description="Se borra la compra. Los productos dados de alta quedan en el catálogo."
                  okText="Descartar" cancelText="Volver"
                  onConfirm={() => accion(() => reabrirPedidos(compra.id), 'Compra descartada', () => navigate('/compras'))}>
                  <Button icon={<DeleteOutlined />} danger>Descartar compra</Button>
                </Popconfirm>
              ) : (
                <Popconfirm title="¿Reabrir la toma de pedidos?" description="Se descarta esta compra y se pueden volver a agregar productos de esta lista."
                  okText="Reabrir" cancelText="Volver"
                  onConfirm={() => accion(() => reabrirPedidos(compra.id), 'Toma de pedidos reabierta', () => navigate('/compras'))}>
                  <Button icon={<RollbackOutlined />} danger>Reabrir pedidos</Button>
                </Popconfirm>
              )}
            </Flex>
          )}
        </Card>

        {deposito && editable && (
          <Card title="Agregar producto" size="small">
            <Flex gap={8} wrap align="end">
              <Flex vertical gap={4} style={{ flex: '1 1 280px', minWidth: 0 }}>
                <span>Producto de {compra.proveedorNombre}</span>
                <Select showSearch allowClear placeholder="Buscar por nombre o código" loading={productos == null}
                  value={agregando.productoId} style={{ width: '100%' }}
                  filterOption={(input, o) => normalizar(String(o?.label ?? '')).includes(normalizar(input))}
                  options={(productos ?? []).map((p) => ({
                    value: p.id,
                    label: `${p.nombre}${p.presentacion ? ` ${p.presentacion}` : ''} · bulto x ${p.unidadesPorBulto} · ${p.codigoBarras}`,
                  }))}
                  onChange={(v?: number) => (v == null ? setAgregando({ bultos: 1, unidades: 0, costo: null }) : elegirProducto(v))} />
              </Flex>
              <Flex vertical gap={4}>
                <span>Bultos</span>
                <InputNumber min={0} precision={0} value={agregando.bultos} style={{ width: 90 }} inputMode="numeric"
                  onChange={(v) => setAgregando({ ...agregando, bultos: v ?? 0 })} />
              </Flex>
              {compra.vendeSuelto && (
                <Flex vertical gap={4}>
                  <span>Unidades sueltas</span>
                  <InputNumber min={0} precision={0} value={agregando.unidades} style={{ width: 110 }} inputMode="numeric"
                    onChange={(v) => setAgregando({ ...agregando, unidades: v ?? 0 })} />
                </Flex>
              )}
              <Flex vertical gap={4}>
                <span>Costo por unidad</span>
                <InputNumber min={0.01} precision={2} prefix="$" value={agregando.costo} style={{ width: 140 }} inputMode="decimal"
                  onChange={(v) => setAgregando({ ...agregando, costo: v })} />
              </Flex>
              <Button type="primary" icon={<PlusOutlined />} loading={guardando}
                disabled={agregando.productoId == null || cambios.length > 0}
                title={cambios.length > 0 ? 'Guardá los cambios primero' : undefined} onClick={agregarProducto}>
                {compra.items.some((i) => i.productoId === agregando.productoId) ? 'Guardar' : 'Agregar'}
              </Button>
              <Button icon={<PlusOutlined />} onClick={() => setNuevoAbierto(true)}>Producto nuevo</Button>
            </Flex>
          </Card>
        )}
        <NuevoProductoModal open={nuevoAbierto} proveedorId={compra.proveedorId} onCerrar={() => setNuevoAbierto(false)}
          onCreado={(p) => {
            setNuevoAbierto(false);
            const lista = [...(productos ?? []), p];
            setProductos(lista);
            elegirProducto(p.id, lista);
          }} />

        {compra.estado !== 'BORRADOR' && <RecepcionCompra compra={compra} onCambio={aplicar} />}
        <NotasCreditoCompra compra={compra} onCambio={aplicar} />

        {/* Con la recepción empezada, lo que importa está arriba. */}
        {!compra.recepcionIniciada && <Card
          title={`Productos (${filas.length})`}
          extra={!deposito && <Checkbox checked={soloDiferencias} onChange={(e) => setSoloDiferencias(e.target.checked)}>Solo los que sobran o faltan</Checkbox>}
        >
          <Table
            size="small"
            columns={columnas}
            dataSource={filas}
            rowKey="itemListaId"
            scroll={{ x: 'max-content' }}
            locale={deposito ? { emptyText: 'Todavía no agregaste productos' } : undefined}
            pagination={{ pageSize: 100, hideOnSinglePage: true }}
            expandable={{
              rowExpandable: (i) => i.pedidos.length > 0,
              expandedRowRender: (i) => (
                <Flex vertical gap={2} style={{ paddingLeft: 32 }}>
                  <Typography.Text type="secondary">Pedidos con este producto:</Typography.Text>
                  {i.pedidos.map((p) => (
                    <span key={p.pedidoId}>
                      <Link to={`/pedidos/${p.pedidoId}`}>Pedido N° {p.pedidoId}</Link> — {p.clienteNombre}: {p.cantidadTotal} u.
                    </span>
                  ))}
                </Flex>
              ),
            }}
          />
        </Card>}
      </Flex>
    </AppLayout>
  );
}
