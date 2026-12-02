import { useCallback, useEffect, useState } from 'react';
import { Alert, Button, Card, Flex, Popconfirm, Table, Tag, Typography, message } from 'antd';
import { LockOutlined, ShoppingCartOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { useNavigate } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { cerrarPedidos, historialCompras, semanaCompras } from '../api/compras';
import { mensajeDeError } from '../api/client';
import type { Compra, ListaSemana } from '../types';
import { formatearFecha } from '../utils/formato';

/** Cierre de la toma de pedidos por proveedor y compras al mayorista. */
export function ComprasPage() {
  const navigate = useNavigate();
  const [semana, setSemana] = useState<ListaSemana[]>([]);
  const [historial, setHistorial] = useState<Compra[]>([]);
  const [cargando, setCargando] = useState(true);

  const cargar = useCallback(() => {
    Promise.all([semanaCompras(), historialCompras()])
      .then(([s, h]) => {
        setSemana(s);
        setHistorial(h);
      })
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar')))
      .finally(() => setCargando(false));
  }, []);

  useEffect(cargar, [cargar]);

  async function cerrar(l: ListaSemana) {
    try {
      const compra = await cerrarPedidos(l.listaId);
      message.success(`Pedidos de ${l.proveedorNombre} cerrados`);
      navigate(`/compras/${compra.id}`);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudieron cerrar los pedidos'));
    }
  }

  const columnas: ColumnsType<ListaSemana> = [
    { title: 'Proveedor', dataIndex: 'proveedorNombre' },
    { title: 'Lista cargada', dataIndex: 'fechaCarga', render: formatearFecha },
    { title: 'Productos pedidos', dataIndex: 'productosPedidos', align: 'right' },
    { title: 'Unidades', dataIndex: 'unidadesPedidas', align: 'right' },
    {
      title: 'Estado',
      render: (_, l) => {
        if (!l.pedidosCerrados) return <Tag color="blue">Tomando pedidos</Tag>;
        if (l.compraEstado === 'RECIBIDA') return <Tag color="blue">Mercadería recibida</Tag>;
        if (l.compraEstado === 'CONFIRMADA') return <Tag color="green">Confirmada · falta recibir</Tag>;
        return <Tag color="orange">Pedidos cerrados · armando compra</Tag>;
      },
    },
    {
      width: 220,
      render: (_, l) =>
        l.compraId ? (
          <Button icon={<ShoppingCartOutlined />} onClick={() => navigate(`/compras/${l.compraId}`)}>Ver compra</Button>
        ) : (
          <Popconfirm
            title={`¿Cerrar la toma de pedidos de ${l.proveedorNombre}?`}
            description="No se van a poder agregar productos de esta lista a los pedidos (sí bajar cantidades). Se puede reabrir mientras la compra no esté confirmada."
            okText="Cerrar pedidos"
            cancelText="Volver"
            onConfirm={() => cerrar(l)}
          >
            <Button type="primary" icon={<LockOutlined />} disabled={l.productosPedidos === 0}>
              Cerrar pedidos y armar compra
            </Button>
          </Popconfirm>
        ),
    },
  ];

  return (
    <AppLayout>
      <Flex vertical gap={16}>
        <Card title="Compras de la semana">
          <Typography.Paragraph type="secondary">
            Cuando termina la toma de pedidos (martes a la tarde), cerrá los pedidos de cada proveedor: el sistema suma lo
            pedido por todos los clientes y arma la compra en bultos. Ahí ajustás los bultos y bajás el Excel para el mayorista.
          </Typography.Paragraph>
          {semana.length === 0 && !cargando && (
            <Alert type="info" showIcon title="No hay listas vigentes. Cargá la lista de la semana de cada proveedor." />
          )}
          <Table columns={columnas} dataSource={semana} rowKey="listaId" loading={cargando} pagination={false} />
        </Card>
        <Card title="Historial de compras" size="small">
          <Table size="small" rowKey="id" dataSource={historial} pagination={{ pageSize: 10 }}
            onRow={(c) => ({ onClick: () => navigate(`/compras/${c.id}`), style: { cursor: 'pointer' } })}
            columns={[
              { title: 'N°', dataIndex: 'id', width: 70 },
              { title: 'Fecha', dataIndex: 'fecha', render: formatearFecha },
              { title: 'Proveedor', dataIndex: 'proveedorNombre' },
              { title: 'Bultos', dataIndex: 'totalBultos', align: 'right' },
              { title: 'Armó', dataIndex: 'usuarioNombre', render: (v) => v ?? '—' },
              {
                title: 'Estado',
                dataIndex: 'estado',
                render: (e: string) => (e === 'RECIBIDA' ? <Tag color="blue">Recibida</Tag>
                  : e === 'CONFIRMADA' ? <Tag color="green">Confirmada · falta recibir</Tag> : <Tag color="orange">Borrador</Tag>),
              },
            ]} />
        </Card>
      </Flex>
    </AppLayout>
  );
}
