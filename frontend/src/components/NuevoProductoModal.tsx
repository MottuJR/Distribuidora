import { useEffect, useState } from 'react';
import { Form, Input, InputNumber, Modal, Select, Typography, message } from 'antd';
import { crearProducto, type CrearProductoPayload } from '../api/productos';
import { listarProveedores } from '../api/proveedores';
import { listarCategorias } from '../api/categorias';
import { mensajeDeError } from '../api/client';
import type { Categoria, Producto, Proveedor } from '../types';
import { normalizar } from '../utils/formato';

interface Props {
  open: boolean;
  /** Si viene, el producto es de ese proveedor (ej. desde una compra para el depósito). */
  proveedorId?: number;
  onCerrar: () => void;
  onCreado: (p: Producto) => void;
}

/** Alta a mano de un producto que no viene en la lista de la semana. El código de barras es opcional. */
export function NuevoProductoModal({ open, proveedorId, onCerrar, onCreado }: Props) {
  const [form] = Form.useForm<CrearProductoPayload>();
  const [proveedores, setProveedores] = useState<Proveedor[]>([]);
  const [categorias, setCategorias] = useState<Categoria[]>([]);
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    if (!open) return;
    form.resetFields();
    form.setFieldsValue({ proveedorId, unidadesPorBulto: 1 });
    if (proveedorId == null) listarProveedores().then(setProveedores).catch(() => undefined);
    listarCategorias().then(setCategorias).catch(() => undefined);
  }, [open, proveedorId, form]);

  async function guardar() {
    const v = await form.validateFields();
    setGuardando(true);
    try {
      const p = await crearProducto({ ...v, proveedorId: proveedorId ?? v.proveedorId });
      message.success(`${p.nombre} dado de alta (código ${p.codigoBarras})`);
      onCreado(p);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo dar de alta el producto'));
    } finally {
      setGuardando(false);
    }
  }

  const buscar = (input: string, o?: { label?: unknown }) => normalizar(String(o?.label ?? '')).includes(normalizar(input));

  return (
    <Modal open={open} title="Producto nuevo" okText="Dar de alta" cancelText="Volver" confirmLoading={guardando}
      onOk={guardar} onCancel={onCerrar} destroyOnHidden>
      <Typography.Paragraph type="secondary">
        Para productos que no vienen en la lista de la semana. Queda en el catálogo con el mismo formato que los demás.
      </Typography.Paragraph>
      <Form form={form} layout="vertical">
        {proveedorId == null && (
          <Form.Item name="proveedorId" label="Proveedor" rules={[{ required: true, message: 'Elegí el proveedor' }]}>
            <Select showSearch placeholder="Elegí el proveedor" filterOption={buscar}
              options={proveedores.map((p) => ({ value: p.id, label: p.nombre }))} />
          </Form.Item>
        )}
        <Form.Item name="nombre" label="Nombre" rules={[{ required: true, whitespace: true, message: 'Poné el nombre' }]}>
          <Input maxLength={200} placeholder="Ej: JABON EN PAN ALA ECOLAVADO" />
        </Form.Item>
        <Form.Item name="presentacion" label="Presentación">
          <Input maxLength={60} placeholder="Ej: 2 x 200 gr" />
        </Form.Item>
        <Form.Item name="codigoBarras" label="Código de barras (opcional)"
          extra="Si no lo tenés, el sistema le pone uno interno (MAN-…)">
          <Input maxLength={30} inputMode="numeric" />
        </Form.Item>
        <Form.Item name="unidadesPorBulto" label="Unidades por bulto" rules={[{ required: true, message: 'Poné cuántas trae el bulto' }]}>
          <InputNumber min={1} precision={0} style={{ width: '100%' }} inputMode="numeric" />
        </Form.Item>
        <Form.Item name="costoUnitario" label="Costo por unidad" rules={[{ required: true, message: 'Poné el costo por unidad' }]}>
          <InputNumber min={0.01} precision={2} prefix="$" style={{ width: '100%' }} inputMode="decimal" />
        </Form.Item>
        <Form.Item name="categoriaId" label="Categoría">
          <Select allowClear showSearch placeholder="Sin categoría" filterOption={buscar}
            options={categorias.map((c) => ({ value: c.id, label: c.nombre }))} />
        </Form.Item>
        <Form.Item name="margenPorcentaje" label="Margen propio (opcional)" extra="Vacío = el de la categoría, el del proveedor o el general">
          <InputNumber min={0} precision={2} suffix="%" style={{ width: '100%' }} inputMode="decimal" />
        </Form.Item>
      </Form>
    </Modal>
  );
}
