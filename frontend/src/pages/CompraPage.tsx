import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Alert, Button, Card, Checkbox, Flex, InputNumber, Popconfirm, Space, Spin, Statistic, Table, Tag, Typography, message,
} from 'antd';
import { CheckOutlined, DownloadOutlined, RollbackOutlined, SaveOutlined, ThunderboltOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { actualizarBultos, confirmarCompra, descargarExcelCompra, obtenerCompra, reabrirPedidos } from '../api/compras';
import { mensajeDeError } from '../api/client';
import type { Compra, ItemCompra } from '../types';
import { formatearFecha, formatearPesos } from '../utils/formato';
import { RecepcionCompra } from '../components/RecepcionCompra';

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

  const aplicar = useCallback((c: Compra) => {
    setCompra(c);
    setBultos(new Map(c.items.map((i) => [i.itemListaId, i.bultos])));
    setSueltas(new Map(c.items.map((i) => [i.itemListaId, i.unidadesSueltas])));
  }, []);

  useEffect(() => {
    obtenerCompra(Number(id)).then(aplicar).catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la compra')));
  }, [id, aplicar]);

  const editable = compra?.estado === 'BORRADOR';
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
    { title: 'Pedido', dataIndex: 'unidadesPedidas', align: 'right', render: (v: number) => `${v} u.` },
    {
      title: 'Sugerido',
      align: 'right',
      render: (_, i) => [i.bultosSugeridos > 0 && `${i.bultosSugeridos} b.`, i.sueltasSugeridas > 0 && `${i.sueltasSugeridas} u.`]
        .filter(Boolean).join(' + ') || '0',
    },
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
    { title: 'Diferencia', render: (_, i) => <Diferencia valor={diferencia(i)} /> },
    {
      title: 'Costo',
      align: 'right',
      render: (_, i) => formatearPesos(compradas(i) * i.costoUnitario),
    },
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
                <Tag color="orange">Borrador · pedidos cerrados</Tag>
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
            <Statistic title="Sobran (van a stock)" value={`${totales.sobran} u.`} />
            <Statistic title="Faltan (bajar pedidos)" value={`${totales.faltan} u.`}
              styles={totales.faltan ? { content: { color: '#cf1322' } } : undefined} />
          </Flex>
          {!compra.tieneExcelOriginal && (
            <Alert type="info" showIcon style={{ marginBottom: 12 }}
              title="Este proveedor no tiene un Excel para completar: se genera una planilla de pedido (precio por unidad, bultos, unidades sueltas y total)." />
          )}
          {compra.vendeSuelto && editable && (
            <Alert type="info" showIcon style={{ marginBottom: 12 }}
              title={`${compra.proveedorNombre} vende por unidad: se sugiere exactamente lo que pidieron los clientes. Podés subir a medio bulto o bulto entero.`} />
          )}
          {editable && (
            <Flex gap={8} wrap>
              <Button type="primary" icon={<SaveOutlined />} disabled={cambios.length === 0} loading={guardando} onClick={guardar}>
                Guardar cambios {cambios.length > 0 && `(${cambios.length})`}
              </Button>
              <Button icon={<ThunderboltOutlined />} onClick={usarSugeridos}>Usar los sugeridos</Button>
              <Popconfirm title="¿Confirmar la compra?" description="Ya se le pasó el pedido al proveedor. Después no se puede editar."
                okText="Confirmar" cancelText="Volver" disabled={cambios.length > 0}
                onConfirm={() => accion(() => confirmarCompra(compra.id).then(aplicar), 'Compra confirmada')}>
                <Button icon={<CheckOutlined />} disabled={cambios.length > 0}>Confirmar compra</Button>
              </Popconfirm>
              <Popconfirm title="¿Reabrir la toma de pedidos?" description="Se descarta esta compra y se pueden volver a agregar productos de esta lista."
                okText="Reabrir" cancelText="Volver"
                onConfirm={() => accion(() => reabrirPedidos(compra.id), 'Toma de pedidos reabierta', () => navigate('/compras'))}>
                <Button icon={<RollbackOutlined />} danger>Reabrir pedidos</Button>
              </Popconfirm>
            </Flex>
          )}
        </Card>

        {compra.estado !== 'BORRADOR' && <RecepcionCompra compra={compra} onCambio={aplicar} />}

        {/* Con la recepción empezada, lo que importa está arriba. */}
        {!compra.recepcionIniciada && <Card
          title={`Productos (${filas.length})`}
          extra={<Checkbox checked={soloDiferencias} onChange={(e) => setSoloDiferencias(e.target.checked)}>Solo los que sobran o faltan</Checkbox>}
        >
          <Table
            size="small"
            columns={columnas}
            dataSource={filas}
            rowKey="itemListaId"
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
