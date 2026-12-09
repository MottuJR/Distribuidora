import { useEffect, useState } from 'react';
import { Form, Input, InputNumber, Modal, Typography, message } from 'antd';
import { registrarRotura } from '../api/pedidos';
import { mensajeDeError } from '../api/client';
import type { Pedido } from '../types';
import { formatearPesos } from '../utils/formato';

export interface LineaRota {
  clave: string;
  descripcion: string;
  total: number;
  precioUnitario: number;
}

interface Props {
  pedidoId: number;
  linea: LineaRota | null;
  onCerrar: () => void;
  onRegistrado: (pedido: Pedido) => void;
}

/** Se rompió en el reparto: esas unidades se le sacan al pedido y quedan como pérdida de mercadería. */
export function RoturaModal({ pedidoId, linea, onCerrar, onRegistrado }: Props) {
  const [form] = Form.useForm<{ unidades: number; motivo: string }>();
  const unidades = Form.useWatch('unidades', form) ?? 0;
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    if (linea) form.setFieldsValue({ unidades: 1, motivo: '' });
  }, [linea, form]);

  async function guardar() {
    if (!linea) return;
    const v = await form.validateFields();
    setGuardando(true);
    try {
      const pedido = await registrarRotura(pedidoId, linea.clave, v.unidades, v.motivo);
      message.success('Anotado: se sacó del pedido');
      onRegistrado(pedido);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo anotar'));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <Modal open={linea != null} title={linea ? `Se rompió en el reparto: ${linea.descripcion}` : undefined}
      okText="Anotar" cancelText="Volver" confirmLoading={guardando} onOk={guardar} onCancel={onCerrar} destroyOnHidden>
      <Typography.Paragraph type="secondary">
        Se le sacan al pedido (el cliente no las paga) y quedan como pérdida de mercadería. Se guarda en el momento.
      </Typography.Paragraph>
      <Form form={form} layout="vertical">
        <Form.Item name="unidades" label={`Unidades rotas${linea ? ` (el pedido tiene ${linea.total})` : ''}`}
          rules={[{ required: true, message: 'Cuántas' }]}>
          <InputNumber min={1} max={linea?.total} precision={0} inputMode="numeric" style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item name="motivo" label="Qué pasó" rules={[{ required: true, whitespace: true, message: 'Contá qué pasó' }]}>
          <Input maxLength={300} placeholder="Ej: se cayó la caja al bajarla" />
        </Form.Item>
        {linea && unidades > 0 && (
          <Typography.Text>Se le descuenta al cliente: <b>{formatearPesos(unidades * linea.precioUnitario)}</b></Typography.Text>
        )}
      </Form>
    </Modal>
  );
}
