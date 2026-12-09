import { useEffect, useMemo, useState } from 'react';
import { Alert, Flex, Form, Input, InputNumber, Modal, Segmented, Select, Spin, Typography, message } from 'antd';
import { acreditableDePedido, crearNotaCredito, MOTIVOS_NOTA } from '../api/notasCredito';
import { buscarPedidos } from '../api/pedidos';
import { mensajeDeError } from '../api/client';
import type { DestinoDevolucion, LineaAcreditable, MotivoNotaCredito, NotaCredito, Pedido } from '../types';
import { formatearPesos } from '../utils/formato';

interface Props {
  open: boolean;
  clienteId: number;
  clienteNombre: string;
  /** Abierta desde un pedido entregado: ya viene elegido. Desde la cuenta del cliente se puede elegir uno o no. */
  pedidoId?: number | null;
  onCerrar: () => void;
  onCreada: (nota: NotaCredito) => void;
}

interface Devuelto {
  unidades: number;
  destino: DestinoDevolucion;
}

/** Nota de crédito al cliente: productos de un pedido entregado (vuelven al depósito o se pierden) y/o un monto. */
export function NotaCreditoModal({ open, clienteId, clienteNombre, pedidoId, onCerrar, onCreada }: Props) {
  const [form] = Form.useForm<{ motivo: MotivoNotaCredito; montoLibre: number | null; detalle: string }>();
  const montoLibre = Form.useWatch('montoLibre', form) ?? 0;
  const [pedidos, setPedidos] = useState<Pedido[]>([]);
  const [pedido, setPedido] = useState<number | null>(null);
  const [lineas, setLineas] = useState<LineaAcreditable[] | null>(null);
  const [devueltos, setDevueltos] = useState<Record<string, Devuelto>>({});
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    if (!open) return;
    form.setFieldsValue({ motivo: 'DEVOLUCION', montoLibre: null, detalle: '' });
    setDevueltos({});
    setPedido(pedidoId ?? null);
    if (pedidoId == null) {
      buscarPedidos({ clienteId, estado: 'ENTREGADO' })
        .then((ps) => setPedidos(ps.sort((a, b) => b.id - a.id)))
        .catch(() => setPedidos([]));
    }
  }, [open, pedidoId, clienteId, form]);

  useEffect(() => {
    setDevueltos({});
    if (pedido == null) {
      setLineas(null);
      return;
    }
    setLineas(null);
    acreditableDePedido(pedido)
      .then(setLineas)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar el pedido')));
  }, [pedido]);

  const totalItems = useMemo(() => (lineas ?? []).reduce(
    (acc, l) => acc + (devueltos[l.clave]?.unidades ?? 0) * l.precioUnitario, 0), [lineas, devueltos]);
  const total = totalItems + (montoLibre || 0);

  function cambiar(clave: string, cambio: Partial<Devuelto>) {
    setDevueltos((d) => ({ ...d, [clave]: { ...(d[clave] ?? { unidades: 0, destino: 'DEPOSITO' }), ...cambio } }));
  }

  async function guardar() {
    const v = await form.validateFields();
    const items = Object.entries(devueltos).filter(([, d]) => d.unidades > 0)
      .map(([clave, d]) => ({ clave, unidades: d.unidades, destino: d.destino }));
    if (total <= 0) {
      message.warning('Cargá unidades devueltas o un monto');
      return;
    }
    setGuardando(true);
    try {
      const nota = await crearNotaCredito({
        clienteId, pedidoId: items.length > 0 ? pedido : null, motivo: v.motivo,
        detalle: v.detalle?.trim() || null, montoLibre: v.montoLibre || 0, items,
      });
      message.success(`Nota de crédito N° ${nota.id} por ${formatearPesos(nota.total)}`);
      onCreada(nota);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo hacer la nota de crédito'));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <Modal open={open} title={`Nota de crédito a ${clienteNombre}`} okText="Hacer la nota" cancelText="Volver"
      confirmLoading={guardando} onOk={guardar} onCancel={onCerrar} destroyOnHidden width={640}>
      <Typography.Paragraph type="secondary">
        Le baja la cuenta al cliente y se descuenta de lo vendido. Lo que vuelve al depósito se puede vender de nuevo;
        lo que se tira cuenta como pérdida de mercadería.
      </Typography.Paragraph>
      <Form form={form} layout="vertical">
        <Form.Item name="motivo" label="Motivo" rules={[{ required: true }]}>
          <Select options={MOTIVOS_NOTA} />
        </Form.Item>

        {pedidoId == null && (
          <Form.Item label="Productos de un pedido entregado (opcional)">
            <Select allowClear placeholder="Sin productos, solo un monto" value={pedido ?? undefined}
              onChange={(v) => setPedido(v ?? null)}
              options={pedidos.map((p) => ({
                value: p.id,
                label: `N° ${p.id} · ${new Date(p.fechaEntrega ?? p.fecha).toLocaleDateString('es-AR')} · ${formatearPesos(p.total)}`,
              }))} />
          </Form.Item>
        )}

        {pedido != null && lineas == null && <Spin style={{ display: 'block', margin: '12px auto' }} />}
        {lineas && (
          <Flex vertical gap={8} style={{ marginBottom: 16 }}>
            {pedidoId != null && <Typography.Text strong>Pedido N° {pedido}</Typography.Text>}
            {lineas.map((l) => {
              const d = devueltos[l.clave];
              return (
                <Flex key={l.clave} wrap gap={8} align="center" justify="space-between"
                  style={{ borderBottom: '1px solid rgba(128,128,128,0.2)', paddingBottom: 8 }}>
                  <div style={{ flex: '1 1 220px', minWidth: 0 }}>
                    <div>{l.descripcion}{l.presentacion ? ` ${l.presentacion}` : ''}</div>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                      {formatearPesos(l.precioUnitario)} c/u · vendidas {l.vendidas}
                      {l.disponibles < l.vendidas ? ` · ya devueltas ${l.vendidas - l.disponibles}` : ''}
                    </Typography.Text>
                  </div>
                  <Flex gap={8} align="center" wrap>
                    <InputNumber min={0} max={l.disponibles} precision={0} inputMode="numeric" disabled={l.disponibles === 0}
                      placeholder="0" value={d?.unidades || null} style={{ width: 80 }} suffix="u."
                      onChange={(v) => cambiar(l.clave, { unidades: v ?? 0 })} />
                    <Segmented size="small" value={d?.destino ?? 'DEPOSITO'} disabled={!d?.unidades}
                      onChange={(v) => cambiar(l.clave, { destino: v as DestinoDevolucion })}
                      options={[{ value: 'DEPOSITO', label: 'Al depósito' }, { value: 'PERDIDA', label: 'Se tira' }]} />
                  </Flex>
                </Flex>
              );
            })}
          </Flex>
        )}

        <Form.Item name="montoLibre" label="Monto aparte (opcional)"
          extra="Para un descuento o una diferencia de precio, sin productos">
          <InputNumber min={0} precision={2} prefix="$" inputMode="decimal" style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item name="detalle" label="Detalle (opcional)">
          <Input maxLength={300} placeholder="Ej: vino una caja de leche vencida" />
        </Form.Item>
      </Form>
      {total > 0
        ? <Alert type="info" showIcon title={<>Total de la nota: <b>{formatearPesos(total)}</b></>} />
        : <Typography.Text type="secondary">Cargá unidades devueltas o un monto.</Typography.Text>}
    </Modal>
  );
}
