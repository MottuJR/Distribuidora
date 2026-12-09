import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Form, InputNumber, Modal, Select, Spin, Typography, message } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { AppLayout } from '../layout/AppLayout';
import { anotarLoQueSaque, miCuenta, paraSacarDelDeposito, type CuentaEmpleado, type ProductoParaSacar } from '../api/empleados';
import { mensajeDeError } from '../api/client';
import { CuentaEmpleadoVista } from '../components/CuentaEmpleadoVista';
import { useEsCelular } from '../hooks/useEsCelular';
import { formatearPesos, normalizar } from '../utils/formato';

/** Cada empleado ve lo que se le pagó y lo que sacó del depósito, y puede anotarse lo que saca. */
export function MiCuentaPage() {
  const esCelular = useEsCelular();
  const [cuenta, setCuenta] = useState<CuentaEmpleado | null>(null);
  const [abierto, setAbierto] = useState(false);
  const [deposito, setDeposito] = useState<ProductoParaSacar[] | null>(null);
  const [form] = Form.useForm<{ productoId: number; cantidad: number }>();
  const productoId = Form.useWatch('productoId', form);
  const cantidad = Form.useWatch('cantidad', form) ?? 0;
  const [guardando, setGuardando] = useState(false);

  const cargar = useCallback(() => {
    miCuenta().then(setCuenta).catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar tu cuenta')));
  }, []);
  useEffect(cargar, [cargar]);

  function abrir() {
    setDeposito(null);
    form.setFieldsValue({ productoId: undefined, cantidad: 1 });
    setAbierto(true);
    paraSacarDelDeposito().then(setDeposito)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar el depósito')));
  }

  const item = deposito?.find((p) => p.productoId === productoId);

  async function guardar() {
    const v = await form.validateFields();
    setGuardando(true);
    try {
      await anotarLoQueSaque(v.productoId, v.cantidad);
      message.success('Anotado en tu cuenta');
      setAbierto(false);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo anotar'));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <AppLayout>
      <Card title="Mi cuenta"
        extra={<Button type="primary" icon={<PlusOutlined />} size={esCelular ? 'large' : undefined} onClick={abrir}>
          Anotar lo que saqué
        </Button>}>
        <Typography.Paragraph type="secondary">
          Lo que te pagaron (sueldos y adelantos) y lo que sacaste del depósito. Lo que dice "Lo debe" se te descuenta
          cuando te pagan, salvo que te lo bonifiquen.
        </Typography.Paragraph>
        {cuenta ? <CuentaEmpleadoVista cuenta={cuenta} /> : <Spin />}
      </Card>

      <Modal open={abierto} title="Anotar lo que saqué del depósito" okText="Anotar" cancelText="Volver"
        confirmLoading={guardando} onOk={guardar} onCancel={() => setAbierto(false)} destroyOnHidden>
        <Typography.Paragraph type="secondary">
          Sale del depósito y te queda anotado en tu cuenta. Si te equivocaste, avisale al dueño o al depósito para anularlo.
        </Typography.Paragraph>
        <Form form={form} layout="vertical">
          <Form.Item name="productoId" label="Producto" rules={[{ required: true, message: 'Elegí el producto' }]}>
            <Select showSearch loading={deposito == null} placeholder="Buscá por nombre o código"
              filterOption={(input, o) => normalizar(String(o?.label ?? '')).includes(normalizar(input))}
              notFoundContent={deposito?.length === 0 ? 'No hay nada en el depósito' : undefined}
              options={(deposito ?? []).map((p) => ({
                value: p.productoId,
                label: `${p.nombre}${p.presentacion ? ` ${p.presentacion}` : ''} · ${p.codigoBarras} (hay ${p.cantidad})`,
              }))} />
          </Form.Item>
          <Form.Item name="cantidad" label={`Unidades${item ? ` (hay ${item.cantidad})` : ''}`}
            rules={[{ required: true, message: 'Cuántas' }]}>
            <InputNumber min={1} max={item?.cantidad} precision={0} inputMode="numeric" style={{ width: '100%' }} />
          </Form.Item>
          {item && cantidad > 0 && (
            <Typography.Paragraph>
              Te queda anotado: <b>{formatearPesos(item.precioUnitario * cantidad)}</b>
              <Typography.Text type="secondary"> ({formatearPesos(item.precioUnitario)} c/u)</Typography.Text>
            </Typography.Paragraph>
          )}
        </Form>
      </Modal>
    </AppLayout>
  );
}
