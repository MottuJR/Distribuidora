import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Form, Input, InputNumber, Modal, Radio, Switch, Table, Tag, message } from 'antd';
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
  const [form] = Form.useForm<CategoriaPayload & { tipoMargen: 'general' | 'propio' }>();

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
    form.setFieldsValue({
      ...(categoria ?? { activo: true, margenPorcentaje: null }),
      tipoMargen: categoria?.margenPorcentaje != null ? 'propio' : 'general',
    });
    setModalAbierto(true);
  }

  async function guardar() {
    const { tipoMargen, ...values } = await form.validateFields();
    setGuardando(true);
    try {
      // "Usar el general": se borra el margen de la categoría.
      const payload = { ...values, margenPorcentaje: tipoMargen === 'propio' ? values.margenPorcentaje ?? null : null };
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
          <Form.Item name="tipoMargen" label="Margen" extra="Un producto con margen propio lo pisa.">
            <Radio.Group options={[
              { value: 'general', label: 'El margen general' },
              { value: 'propio', label: 'Propio de esta categoría' },
            ]} />
          </Form.Item>
          <Form.Item noStyle shouldUpdate={(a, b) => a.tipoMargen !== b.tipoMargen}>
            {({ getFieldValue }) => getFieldValue('tipoMargen') === 'propio' && (
              <Form.Item name="margenPorcentaje" label="Margen de la categoría (%)"
                rules={[{ required: true, message: 'Ingresá el margen' }]}>
                <InputNumber min={0} step={1} suffix="%" style={{ width: '100%' }} />
              </Form.Item>
            )}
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
