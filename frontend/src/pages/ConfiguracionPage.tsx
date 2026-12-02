import { useEffect, useState } from 'react';
import { Button, Card, Form, InputNumber, Typography, message } from 'antd';
import { AppLayout } from '../layout/AppLayout';
import { actualizarConfiguracion, obtenerConfiguracion, type Configuracion } from '../api/configuracion';
import { mensajeDeError } from '../api/client';

export function ConfiguracionPage() {
  const [form] = Form.useForm<Configuracion>();
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    obtenerConfiguracion()
      .then((c) => form.setFieldsValue(c))
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la configuración')));
  }, [form]);

  async function guardar(values: Configuracion) {
    setGuardando(true);
    try {
      form.setFieldsValue(await actualizarConfiguracion(values));
      message.success('Margen general guardado');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar'));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <AppLayout>
      <Card title="Configuración" style={{ maxWidth: 640 }}>
        <Typography.Paragraph type="secondary">
          Precio de venta = costo del proveedor + margen. El margen se toma, en este orden, del{' '}
          <b>producto</b> (si tiene uno propio), de su <b>categoría</b>, o este <b>margen general</b>, que se
          aplica a toda la lista. Los precios quedan con centavos.
        </Typography.Paragraph>
        <Form form={form} layout="vertical" onFinish={guardar}>
          <Form.Item
            name="margenGeneral"
            label="Margen general (%)"
            rules={[{ required: true, message: 'Ingresá el margen' }]}
          >
            <InputNumber min={0} max={1000} step={1} style={{ width: 160 }} addonAfter="%" />
          </Form.Item>
          <Button type="primary" htmlType="submit" loading={guardando}>
            Guardar
          </Button>
        </Form>
      </Card>
    </AppLayout>
  );
}
