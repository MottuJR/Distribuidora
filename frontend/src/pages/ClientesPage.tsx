import { useCallback, useEffect, useMemo, useState } from 'react';
import { Button, Card, Drawer, Flex, Form, Input, Modal, Space, Switch, Table, Tag, Tooltip, Typography, message } from 'antd';
import { EditOutlined, HistoryOutlined, PlusOutlined, SearchOutlined } from '@ant-design/icons';
import { useNavigate } from 'react-router-dom';
import { buscarPedidos } from '../api/pedidos';
import { formatearFecha, formatearPesos } from '../utils/formato';
import type { ColumnsType } from 'antd/es/table';
import { AppLayout } from '../layout/AppLayout';
import { actualizarCliente, crearCliente, listarClientes, type ClientePayload } from '../api/clientes';
import { mensajeDeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ESTADOS_PEDIDO, type Cliente, type EstadoPedido, type Pedido } from '../types';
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
  const navigate = useNavigate();
  const [historialDe, setHistorialDe] = useState<Cliente | null>(null);
  const [historial, setHistorial] = useState<Pedido[] | null>(null);

  function verHistorial(cliente: Cliente) {
    setHistorialDe(cliente);
    setHistorial(null);
    buscarPedidos({ clienteId: cliente.id })
      .then(setHistorial)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar el historial')));
  }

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
      width: 100,
      render: (_, c) => (
        <Space size={0}>
          <Tooltip title="Historial de pedidos">
            <Button type="text" icon={<HistoryOutlined />} onClick={() => verHistorial(c)} />
          </Tooltip>
          {puedeEditar && <Button type="text" icon={<EditOutlined />} onClick={() => abrir(c)} />}
        </Space>
      ),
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

      <Drawer size={720} open={historialDe != null} onClose={() => setHistorialDe(null)}
        title={historialDe && `Pedidos de ${historialDe.nombre}`}>
        <Table size="small" rowKey="id" loading={historial == null} dataSource={historial ?? []}
          pagination={{ pageSize: 20 }}
          onRow={(p) => ({ onClick: () => navigate(`/pedidos/${p.id}`), style: { cursor: 'pointer' } })}
          columns={[
            { title: 'N°', dataIndex: 'id', width: 70 },
            { title: 'Fecha', dataIndex: 'fecha', render: formatearFecha },
            { title: 'Vendedor', dataIndex: 'vendedorNombre' },
            { title: 'Total', dataIndex: 'total', align: 'right', render: formatearPesos },
            {
              title: 'Estado',
              dataIndex: 'estado',
              render: (e: EstadoPedido) => <Tag color={ESTADOS_PEDIDO[e].color}>{ESTADOS_PEDIDO[e].label}</Tag>,
            },
          ]} />
      </Drawer>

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
