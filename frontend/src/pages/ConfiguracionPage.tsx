import { useEffect, useState } from 'react';
import { Button, Card, Flex, Form, InputNumber, Space, Typography, message } from 'antd';
import { AppLayout } from '../layout/AppLayout';
import { actualizarConfiguracion, obtenerConfiguracion, type Configuracion } from '../api/configuracion';
import { cambiarMargenProveedor, listarProveedores } from '../api/proveedores';
import { mensajeDeError } from '../api/client';
import type { Proveedor } from '../types';

export function ConfiguracionPage() {
  const [form] = Form.useForm<Configuracion>();
  const [guardando, setGuardando] = useState(false);
  const [margenGeneral, setMargenGeneral] = useState<number | null>(null);
  const [proveedores, setProveedores] = useState<Proveedor[]>([]);
  /** Lo que se escribió y todavía no se guardó, por proveedor (null = vacío = usa el general). */
  const [cambios, setCambios] = useState<Record<number, number | null>>({});
  const [guardandoProveedor, setGuardandoProveedor] = useState<number | null>(null);

  useEffect(() => {
    obtenerConfiguracion()
      .then((c) => {
        form.setFieldsValue(c);
        setMargenGeneral(c.margenGeneral);
      })
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la configuración')));
    listarProveedores()
      .then((ps) => setProveedores(ps.filter((p) => p.activo)))
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los proveedores')));
  }, [form]);

  async function guardar(values: Configuracion) {
    setGuardando(true);
    try {
      const c = await actualizarConfiguracion(values);
      form.setFieldsValue(c);
      setMargenGeneral(c.margenGeneral);
      message.success('Margen general guardado');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar'));
    } finally {
      setGuardando(false);
    }
  }

  async function guardarProveedor(p: Proveedor) {
    const margen = cambios[p.id] ?? null;
    setGuardandoProveedor(p.id);
    try {
      const actualizado = await cambiarMargenProveedor(p.id, margen);
      setProveedores((ps) => ps.map((x) => (x.id === p.id ? actualizado : x)));
      setCambios((c) => {
        const resto = { ...c };
        delete resto[p.id];
        return resto;
      });
      message.success(margen == null ? `${p.nombre} usa el margen general` : `Margen de ${p.nombre}: ${margen}%`);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar'));
    } finally {
      setGuardandoProveedor(null);
    }
  }

  return (
    <AppLayout>
      <Space direction="vertical" size="middle" style={{ width: '100%', maxWidth: 640 }}>
        <Card title="Configuración">
          <Typography.Paragraph type="secondary">
            Precio de venta = costo del proveedor + margen. El margen se toma, en este orden, del{' '}
            <b>producto</b> (si tiene uno propio), de su <b>categoría</b>, de su <b>proveedor</b> o este{' '}
            <b>margen general</b>. Los precios quedan con centavos.
          </Typography.Paragraph>
          <Form form={form} layout="vertical" onFinish={guardar}>
            <Form.Item
              name="margenGeneral"
              label="Margen general (%)"
              rules={[{ required: true, message: 'Ingresá el margen' }]}
            >
              <InputNumber min={0} max={1000} step={1} style={{ width: 160 }} inputMode="decimal" />
            </Form.Item>
            <Button type="primary" htmlType="submit" loading={guardando}>
              Guardar
            </Button>
          </Form>
        </Card>

        <Card title="Margen por proveedor">
          <Typography.Paragraph type="secondary">
            Para los proveedores que no van con el margen general. Vacío = usa el general. El margen de la categoría
            o el propio de un producto siguen ganando sobre este. Los pedidos ya tomados no cambian (se pueden
            recalcular).
          </Typography.Paragraph>
          {proveedores.length === 0 && <Typography.Text type="secondary">No hay proveedores cargados.</Typography.Text>}
          <Flex vertical gap={12}>
            {proveedores.map((p) => {
              const cambiado = p.id in cambios && cambios[p.id] !== p.margenPorcentaje;
              const valor = p.id in cambios ? cambios[p.id] : p.margenPorcentaje;
              return (
                <Flex key={p.id} gap={8} align="center" wrap>
                  <Typography.Text strong style={{ flex: '1 1 160px' }}>
                    {p.nombre}
                  </Typography.Text>
                  <InputNumber
                    min={0}
                    max={1000}
                    step={1}
                    value={valor}
                    onChange={(v) => setCambios((c) => ({ ...c, [p.id]: v ?? null }))}
                    placeholder={margenGeneral != null ? `General (${margenGeneral})` : 'General'}
                    suffix="%"
                    style={{ width: 150 }}
                    inputMode="decimal"
                    aria-label={`Margen de ${p.nombre}`}
                  />
                  <Button
                    type={cambiado ? 'primary' : 'default'}
                    disabled={!cambiado}
                    loading={guardandoProveedor === p.id}
                    onClick={() => guardarProveedor(p)}
                  >
                    Guardar
                  </Button>
                </Flex>
              );
            })}
          </Flex>
        </Card>
      </Space>
    </AppLayout>
  );
}
