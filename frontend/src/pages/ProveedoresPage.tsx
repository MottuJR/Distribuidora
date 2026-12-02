import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Form, Input, Modal, Switch, Table, Tag, message } from 'antd';
import { EditOutlined, PlusOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { AppLayout } from '../layout/AppLayout';
import { actualizarProveedor, crearProveedor, listarProveedores, type ProveedorPayload } from '../api/proveedores';
import { mensajeDeError } from '../api/client';
import type { Proveedor } from '../types';

export function ProveedoresPage() {
  const [proveedores, setProveedores] = useState<Proveedor[]>([]);
  const [cargando, setCargando] = useState(true);
  const [editando, setEditando] = useState<Proveedor | null>(null);
  const [modalAbierto, setModalAbierto] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [form] = Form.useForm<ProveedorPayload>();

  const cargar = useCallback(() => {
    listarProveedores()
      .then(setProveedores)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los proveedores')))
      .finally(() => setCargando(false));
  }, []);

  useEffect(cargar, [cargar]);

  function abrir(proveedor: Proveedor | null) {
    setEditando(proveedor);
    form.resetFields();
    form.setFieldsValue(proveedor ?? { activo: true, vendeSuelto: false });
    setModalAbierto(true);
  }

  async function guardar() {
    const values = await form.validateFields();
    setGuardando(true);
    try {
      if (editando) {
        await actualizarProveedor(editando.id, values);
      } else {
        await crearProveedor(values);
      }
      message.success('Proveedor guardado');
      setModalAbierto(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el proveedor'));
    } finally {
      setGuardando(false);
    }
  }

  const columnas: ColumnsType<Proveedor> = [
    { title: 'Nombre', dataIndex: 'nombre' },
    { title: 'Contacto', dataIndex: 'contacto', render: (v) => v ?? '—' },
    { title: 'Teléfono', dataIndex: 'telefono', render: (v) => v ?? '—' },
    { title: 'Email', dataIndex: 'email', render: (v) => v ?? '—' },
    {
      title: 'Estado',
      dataIndex: 'activo',
      render: (activo: boolean, p) => (
        <>
          <Tag color={activo ? 'green' : 'default'}>{activo ? 'Activo' : 'Inactivo'}</Tag>
          {p.vendeSuelto && <Tag color="blue">Vende por unidad</Tag>}
        </>
      ),
    },
    { width: 60, render: (_, p) => <Button type="text" icon={<EditOutlined />} onClick={() => abrir(p)} /> },
  ];

  return (
    <AppLayout>
      <Card
        title="Proveedores"
        extra={
          <Button type="primary" icon={<PlusOutlined />} onClick={() => abrir(null)}>
            Nuevo proveedor
          </Button>
        }
      >
        <Table columns={columnas} dataSource={proveedores} rowKey="id" loading={cargando} pagination={false} />
      </Card>

      <Modal
        title={editando ? 'Editar proveedor' : 'Nuevo proveedor'}
        open={modalAbierto}
        onCancel={() => setModalAbierto(false)}
        onOk={guardar}
        confirmLoading={guardando}
      >
        <Form form={form} layout="vertical">
          <Form.Item name="nombre" label="Nombre" rules={[{ required: true, message: 'Ingresá el nombre' }]}>
            <Input />
          </Form.Item>
          <Form.Item name="contacto" label="Contacto">
            <Input />
          </Form.Item>
          <Form.Item name="telefono" label="Teléfono">
            <Input />
          </Form.Item>
          <Form.Item name="email" label="Email" rules={[{ type: 'email', message: 'Email inválido' }]}>
            <Input />
          </Form.Item>
          <Form.Item name="vendeSuelto" label="Vende por unidad" valuePropName="checked"
            extra="Se le puede comprar por unidad, no solo bulto cerrado (ej.: Baggio). La compra sugiere exactamente lo que pidieron los clientes.">
            <Switch />
          </Form.Item>
          {editando && (
            <Form.Item name="activo" label="Activo" valuePropName="checked">
              <Switch />
            </Form.Item>
          )}
        </Form>
      </Modal>
    </AppLayout>
  );
}
