import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Form, Input, InputNumber, Modal, Switch, Table, Tag, message } from 'antd';
import { EditOutlined, PlusOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { AppLayout } from '../layout/AppLayout';
import { actualizarCategoria, crearCategoria, listarCategorias, type CategoriaPayload } from '../api/categorias';
import { mensajeDeError } from '../api/client';
import type { Categoria } from '../types';

export function CategoriasPage() {
  const [categorias, setCategorias] = useState<Categoria[]>([]);
  const [cargando, setCargando] = useState(true);
  const [editando, setEditando] = useState<Categoria | null>(null);
  const [modalAbierto, setModalAbierto] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [form] = Form.useForm<CategoriaPayload>();

  const cargar = useCallback(() => {
    listarCategorias()
      .then(setCategorias)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar las categorías')))
      .finally(() => setCargando(false));
  }, []);

  useEffect(cargar, [cargar]);

  function abrir(categoria: Categoria | null) {
    setEditando(categoria);
    form.resetFields();
    form.setFieldsValue(categoria ?? { activo: true, margenPorcentaje: null });
    setModalAbierto(true);
  }

  async function guardar() {
    const values = await form.validateFields();
    setGuardando(true);
    try {
      const payload = { ...values, margenPorcentaje: values.margenPorcentaje ?? null };
      if (editando) {
        await actualizarCategoria(editando.id, payload);
      } else {
        await crearCategoria(payload);
      }
      message.success('Categoría guardada');
      setModalAbierto(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar la categoría'));
    } finally {
      setGuardando(false);
    }
  }

  const columnas: ColumnsType<Categoria> = [
    { title: 'Nombre', dataIndex: 'nombre' },
    {
      title: 'Margen',
      dataIndex: 'margenPorcentaje',
      render: (v: number | null) => (v != null ? `${v}%` : <span style={{ color: 'var(--ant-color-text-tertiary, #999)' }}>usa el general</span>),
    },
    {
      title: 'Estado',
      dataIndex: 'activo',
      render: (activo: boolean) => <Tag color={activo ? 'green' : 'default'}>{activo ? 'Activa' : 'Inactiva'}</Tag>,
    },
    { width: 60, render: (_, c) => <Button type="text" icon={<EditOutlined />} onClick={() => abrir(c)} /> },
  ];

  return (
    <AppLayout>
      <Card
        title="Categorías"
        extra={
          <Button type="primary" icon={<PlusOutlined />} onClick={() => abrir(null)}>
            Nueva categoría
          </Button>
        }
      >
        <Table columns={columnas} dataSource={categorias} rowKey="id" loading={cargando} pagination={false} />
      </Card>

      <Modal
        title={editando ? 'Editar categoría' : 'Nueva categoría'}
        open={modalAbierto}
        onCancel={() => setModalAbierto(false)}
        onOk={guardar}
        confirmLoading={guardando}
      >
        <Form form={form} layout="vertical">
          <Form.Item name="nombre" label="Nombre" rules={[{ required: true, message: 'Ingresá el nombre' }]}>
            <Input />
          </Form.Item>
          <Form.Item
            name="margenPorcentaje"
            label="Margen de la categoría (%)"
            extra="Vacío: usa el margen general. Un producto con margen propio lo pisa."
          >
            <InputNumber min={0} step={1} style={{ width: '100%' }} />
          </Form.Item>
          {editando && (
            <Form.Item name="activo" label="Activa" valuePropName="checked">
              <Switch />
            </Form.Item>
          )}
        </Form>
      </Modal>
    </AppLayout>
  );
}
