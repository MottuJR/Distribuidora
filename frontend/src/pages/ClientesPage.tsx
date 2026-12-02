import { useCallback, useEffect, useMemo, useState } from 'react';
import { Button, Card, Flex, Form, Input, Modal, Switch, Table, Tag, Typography, message } from 'antd';
import { EditOutlined, PlusOutlined, SearchOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { AppLayout } from '../layout/AppLayout';
import { actualizarCliente, crearCliente, listarClientes, type ClientePayload } from '../api/clientes';
import { mensajeDeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { Cliente } from '../types';
import { normalizar } from '../utils/formato';

export function ClientesPage() {
  const { hasRole } = useAuth();
  const puedeEditar = hasRole('DUENO', 'VENDEDOR');
  const [clientes, setClientes] = useState<Cliente[]>([]);
  const [cargando, setCargando] = useState(true);
  const [busqueda, setBusqueda] = useState('');
  const [editando, setEditando] = useState<Cliente | null>(null);
  const [modalAbierto, setModalAbierto] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [form] = Form.useForm<ClientePayload>();

  const cargar = useCallback(() => {
    listarClientes()
      .then(setClientes)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los clientes')))
      .finally(() => setCargando(false));
  }, []);

  useEffect(cargar, [cargar]);

  const filtrados = useMemo(() => {
    const texto = normalizar(busqueda.trim());
    if (!texto) return clientes;
    return clientes.filter((c) =>
      [c.nombre, c.direccion, c.localidad, c.telefono].some((v) => v && normalizar(v).includes(texto)),
    );
  }, [clientes, busqueda]);

  function abrir(cliente: Cliente | null) {
    setEditando(cliente);
    form.resetFields();
    form.setFieldsValue(cliente ?? { activo: true });
    setModalAbierto(true);
  }

  async function guardar() {
    const values = await form.validateFields();
    setGuardando(true);
    try {
      if (editando) {
        await actualizarCliente(editando.id, values);
      } else {
        await crearCliente(values);
      }
      message.success('Cliente guardado');
      setModalAbierto(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el cliente'));
    } finally {
      setGuardando(false);
    }
  }

  const columnas: ColumnsType<Cliente> = [
    { title: 'Nombre', dataIndex: 'nombre' },
    { title: 'Teléfono', dataIndex: 'telefono', render: (v) => v ?? '—' },
    {
      title: 'Dirección',
      dataIndex: 'direccion',
      render: (v, c) => [v, c.localidad].filter(Boolean).join(', ') || '—',
    },
    {
      title: 'Estado',
      dataIndex: 'activo',
      render: (activo: boolean) => <Tag color={activo ? 'green' : 'default'}>{activo ? 'Activo' : 'Inactivo'}</Tag>,
    },
    {
      width: 60,
      render: (_, c) => puedeEditar && <Button type="text" icon={<EditOutlined />} onClick={() => abrir(c)} />,
    },
  ];

  return (
    <AppLayout>
      <Card
        title="Clientes"
        extra={
          <Flex gap={8}>
            <Input allowClear prefix={<SearchOutlined />} placeholder="Buscar por nombre, dirección o teléfono"
              style={{ width: 300 }} value={busqueda} onChange={(e) => setBusqueda(e.target.value)} />
            {puedeEditar && (
              <Button type="primary" icon={<PlusOutlined />} onClick={() => abrir(null)}>
                Nuevo cliente
              </Button>
            )}
          </Flex>
        }
      >
        <Table columns={columnas} dataSource={filtrados} rowKey="id" loading={cargando}
          pagination={{ pageSize: 50 }} />
      </Card>

      <Modal title={editando ? 'Editar cliente' : 'Nuevo cliente'} open={modalAbierto}
        onCancel={() => setModalAbierto(false)} onOk={guardar} confirmLoading={guardando}>
        <Typography.Paragraph type="secondary">Solo el nombre es obligatorio.</Typography.Paragraph>
        <Form form={form} layout="vertical">
          <Form.Item name="nombre" label="Nombre o comercio" rules={[{ required: true, message: 'Ingresá el nombre' }]}>
            <Input />
          </Form.Item>
          <Flex gap={12}>
            <Form.Item name="telefono" label="Teléfono" style={{ flex: 1 }}>
              <Input />
            </Form.Item>
            <Form.Item name="cuit" label="CUIT" style={{ flex: 1 }}>
              <Input />
            </Form.Item>
          </Flex>
          <Flex gap={12}>
            <Form.Item name="direccion" label="Dirección" style={{ flex: 2 }}>
              <Input />
            </Form.Item>
            <Form.Item name="localidad" label="Localidad" style={{ flex: 1 }}>
              <Input />
            </Form.Item>
          </Flex>
          <Form.Item name="email" label="Email" rules={[{ type: 'email', message: 'Email inválido' }]}>
            <Input />
          </Form.Item>
          <Form.Item name="notas" label="Notas">
            <Input.TextArea rows={2} maxLength={500} />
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
