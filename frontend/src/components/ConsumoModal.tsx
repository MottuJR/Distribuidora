import { useEffect, useState } from 'react';
import { DatePicker, Form, InputNumber, Modal, Select, Typography, message } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { listarEmpleados, registrarConsumo, type Empleado } from '../api/empleados';
import { stockDisponible } from '../api/stock';
import { mensajeDeError } from '../api/client';
import type { ItemStock } from '../types';
import { formatearPesos } from '../utils/formato';

interface Props {
  open: boolean;
  /** Fijo si se abre desde la ficha del empleado. */
  empleadoId?: number;
  /** Fijo si se abre desde un producto del depósito. */
  producto?: ItemStock;
  onCerrar: () => void;
  onRegistrado: () => void;
}

interface FormConsumo {
  empleadoId: number;
  productoId: number;
  cantidad: number;
  fecha: Dayjs;
}

/** Un empleado saca algo del depósito: sale del stock y le queda anotado (al costo + su margen). */
export function ConsumoModal({ open, empleadoId, producto, onCerrar, onRegistrado }: Props) {
  const [form] = Form.useForm<FormConsumo>();
  const [empleados, setEmpleados] = useState<Empleado[]>([]);
  const [stock, setStock] = useState<ItemStock[]>([]);
  const [guardando, setGuardando] = useState(false);
  const empleadoElegido = Form.useWatch('empleadoId', form);
  const productoElegido = Form.useWatch('productoId', form);
  const cantidad = Form.useWatch('cantidad', form) ?? 0;

  useEffect(() => {
    if (!open) return;
    form.setFieldsValue({ empleadoId, productoId: producto?.productoId, cantidad: 1, fecha: dayjs() });
    listarEmpleados().then((es) => setEmpleados(es.filter((e) => e.activo))).catch(() => undefined);
    if (!producto) stockDisponible().then(setStock).catch(() => undefined);
  }, [open, empleadoId, producto, form]);

  const item = producto ?? stock.find((s) => s.productoId === productoElegido);
  const empleado = empleados.find((e) => e.id === empleadoElegido);
  const total = item?.costoUnitario != null && empleado
    ? item.costoUnitario * cantidad * (1 + empleado.margenConsumo / 100) : null;

  async function guardar() {
    const v = await form.validateFields();
    setGuardando(true);
    try {
      await registrarConsumo(v.empleadoId, v.productoId, v.cantidad, v.fecha.format('YYYY-MM-DD'));
      message.success('Anotado');
      onRegistrado();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo anotar'));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <Modal open={open} title={producto ? `Sacar ${producto.nombre}` : 'Sacó del depósito'} okText="Anotar" cancelText="Volver"
      confirmLoading={guardando} onOk={guardar} onCancel={onCerrar} destroyOnHidden>
      <Form form={form} layout="vertical">
        <Form.Item name="empleadoId" label="Empleado" rules={[{ required: true, message: 'Elegí quién' }]} hidden={empleadoId != null}>
          <Select showSearch optionFilterProp="label" placeholder="Quién lo sacó"
            options={empleados.map((e) => ({ value: e.id, label: e.nombre }))} />
        </Form.Item>
        <Form.Item name="productoId" label="Producto del depósito" rules={[{ required: true, message: 'Elegí el producto' }]}
          hidden={producto != null}>
          <Select showSearch optionFilterProp="label" placeholder="Buscá en el depósito"
            options={stock.map((s) => ({ value: s.productoId, label: `${s.nombre} (${s.cantidad} u.)` }))} />
        </Form.Item>
        <Form.Item name="cantidad" label={`Cantidad (unidades${item ? `, hay ${item.cantidad}` : ''})`}
          rules={[{ required: true, message: 'Cuántas' }]}>
          <InputNumber min={1} max={item?.cantidad} precision={0} inputMode="numeric" style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item name="fecha" label="Cuándo">
          <DatePicker format="DD/MM/YYYY" allowClear={false} disabledDate={(d) => d.isAfter(dayjs(), 'day')} />
        </Form.Item>
      </Form>
      {total != null && (
        <Typography.Paragraph>
          Le queda anotado <b>{formatearPesos(total)}</b>
          {empleado && empleado.margenConsumo > 0 ? ` (costo + ${empleado.margenConsumo}%)` : ' (al costo)'}.
          El dueño decide si se lo descuenta del sueldo o se lo bonifica.
        </Typography.Paragraph>
      )}
    </Modal>
  );
}
