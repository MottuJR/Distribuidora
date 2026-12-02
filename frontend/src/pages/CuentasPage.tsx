import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Form, Input, Modal, Switch, Table, Tag, Typography, message } from 'antd';
import { EditOutlined, PlusOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { AppLayout } from '../layout/AppLayout';
import { actualizarCuenta, crearCuenta, listarCuentas, type CuentaDestinoPayload } from '../api/cobros';
import { mensajeDeError } from '../api/client';
import type { CuentaDestino } from '../types';

/** Cuentas a las que los clientes pueden transferir (de la distribuidora o de conocidos). */
export function CuentasPage() {
  const [cuentas, setCuentas] = useState<CuentaDestino[]>([]);
  const [cargando, setCargando] = useState(true);
  const [editando, setEditando] = useState<CuentaDestino | null>(null);
  const [modalAbierto, setModalAbierto] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [form] = Form.useForm<CuentaDestinoPayload>();

  const cargar = useCallback(() => {
    listarCuentas()
      .then(setCuentas)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar las cuentas')))
      .finally(() => setCargando(false));
  }, []);

  useEffect(cargar, [cargar]);

  function abrir(cuenta: CuentaDestino | null) {
    setEditando(cuenta);
    form.resetFields();
    form.setFieldsValue(cuenta ?? { activa: true });
    setModalAbierto(true);
  }

  async function guardar() {
    const values = await form.validateFields();
    setGuardando(true);
    try {
      if (editando) await actualizarCuenta(editando.id, values);
      else await crearCuenta(values);
      message.success('Cuenta guardada');
      setModalAbierto(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar la cuenta'));
    } finally {
      setGuardando(false);
    }
  }

  const columnas: ColumnsType<CuentaDestino> = [
    { title: 'Nombre', dataIndex: 'nombre' },
    { title: 'Titular', dataIndex: 'titular', render: (v) => v ?? '—' },
    { title: 'Alias / CBU', dataIndex: 'aliasCbu', render: (v) => v ?? '—' },
    {
      title: 'Estado',
      dataIndex: 'activa',
      render: (a: boolean) => <Tag color={a ? 'green' : 'default'}>{a ? 'Activa' : 'Inactiva'}</Tag>,
    },
    { width: 60, render: (_, c) => <Button type="text" icon={<EditOutlined />} onClick={() => abrir(c)} /> },
  ];

  return (
    <AppLayout>
      <Card title="Cuentas para transferencias"
        extra={<Button type="primary" icon={<PlusOutlined />} onClick={() => abrir(null)}>Nueva cuenta</Button>}>
        <Typography.Paragraph type="secondary">
          Las cuentas a las que les pueden transferir los clientes. Al cobrar se elige a cuál transfirió.
        </Typography.Paragraph>
        <Table columns={columnas} dataSource={cuentas} rowKey="id" loading={cargando} pagination={false} />
      </Card>
      <Modal title={editando ? 'Editar cuenta' : 'Nueva cuenta'} open={modalAbierto} onCancel={() => setModalAbierto(false)}
        onOk={guardar} confirmLoading={guardando}>
        <Form form={form} layout="vertical">
          <Form.Item name="nombre" label="Nombre" extra="Cómo la reconocen, ej: MP Juan, Banco Nación empresa"
            rules={[{ required: true, message: 'Ingresá el nombre' }]}>
            <Input />
          </Form.Item>
          <Form.Item name="titular" label="Titular"><Input /></Form.Item>
          <Form.Item name="aliasCbu" label="Alias o CBU"><Input /></Form.Item>
          {editando && (
            <Form.Item name="activa" label="Activa" valuePropName="checked"><Switch /></Form.Item>
          )}
        </Form>
      </Modal>
    </AppLayout>
  );
}
