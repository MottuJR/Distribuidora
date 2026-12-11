import { useCallback, useEffect, useState } from 'react';
import { Alert, Button, Card, Flex, Modal, Popconfirm, Select, Table, Tag, Typography, message } from 'antd';
import { InboxOutlined, LockOutlined, ShoppingCartOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { useNavigate } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { cerrarPedidos, historialCompras, notasCreditoPendientes, nuevaCompraDeposito, semanaCompras } from '../api/compras';
import { ItemMovil } from '../components/ItemMovil';
import { DetalleNotaProveedor } from '../components/NotasCreditoCompra';
import { listarProveedores } from '../api/proveedores';
import { bultosDeLaSemana } from '../api/pedidos';
import { BultosAbiertos } from '../components/BultosAbiertos';
import type { BultoConsolidado } from '../types';
import { mensajeDeError } from '../api/client';
import type { Compra, ListaSemana, NotaCreditoProveedor, Proveedor } from '../types';
import { formatearFecha, formatearPesos, normalizar } from '../utils/formato';

/** Cierre de la toma de pedidos por proveedor y compras al mayorista. */
export function ComprasPage() {
  const navigate = useNavigate();
  const [semana, setSemana] = useState<ListaSemana[]>([]);
  const [historial, setHistorial] = useState<Compra[]>([]);
  const [cargando, setCargando] = useState(true);
  const [bultos, setBultos] = useState<BultoConsolidado[] | null>(null);
  const [notasPendientes, setNotasPendientes] = useState<NotaCreditoProveedor[]>([]);
  // Compra para el depósito: se elige el proveedor y se arma a mano.
  const [proveedores, setProveedores] = useState<Proveedor[] | null>(null);
  const [eligiendo, setEligiendo] = useState(false);
  const [proveedorDeposito, setProveedorDeposito] = useState<number>();
  const [creando, setCreando] = useState(false);

  function abrirDeposito() {
    setEligiendo(true);
    if (proveedores == null) listarProveedores().then(setProveedores).catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los proveedores')));
  }

  async function crearDeposito() {
    if (proveedorDeposito == null) return;
    setCreando(true);
    try {
      navigate(`/compras/${(await nuevaCompraDeposito(proveedorDeposito)).id}`);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo crear la compra'));
      setCreando(false);
    }
  }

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
  useEffect(() => {
    bultosDeLaSemana().then(setBultos).catch(() => setBultos([]));
    notasCreditoPendientes().then(setNotasPendientes).catch(() => undefined);
  }, []);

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
        <Card title="Compras de la semana"
          extra={<Button icon={<InboxOutlined />} onClick={abrirDeposito}>Compra para el depósito</Button>}>
          <Typography.Paragraph type="secondary">
            Cuando termina la toma de pedidos (martes a la tarde), cerrá los pedidos de cada proveedor: el sistema suma lo
            pedido por todos los clientes y arma la compra en bultos. Ahí ajustás los bultos y bajás el Excel para el mayorista.
          </Typography.Paragraph>
          {semana.length === 0 && !cargando && (
            <Alert type="info" showIcon title="No hay listas vigentes. Cargá la lista de la semana de cada proveedor." />
          )}
          <Table columns={columnas} dataSource={semana} rowKey="listaId" loading={cargando} pagination={false} />
        </Card>
        {/* Antes de cerrar: los medios bultos y quién los pidió, para llamar al cliente o sacarlos. */}
        <BultosAbiertos filas={bultos ?? []} cargando={bultos == null} />
        {notasPendientes.length > 0 && (
          <Card size="small"
            title={`Notas de crédito a favor: ${formatearPesos(notasPendientes.reduce((s, n) => s + n.total, 0))}`}>
            <Typography.Paragraph type="secondary">
              Lo que los proveedores cobraron y no mandaron. Se aplica en la próxima compra a cada uno (en la compra,
              "Crédito a favor para aplicar").
            </Typography.Paragraph>
            {notasPendientes.map((n) => (
              <ItemMovil key={n.id} onClick={() => navigate(`/compras/${n.compraId}`)}
                titulo={<>{n.proveedorNombre} — {formatearPesos(n.total)}</>}
                detalle={<>
                  <div>Compra N° {n.compraId} · {formatearFecha(n.fecha)}</div>
                  <DetalleNotaProveedor nota={n} />
                </>} />
            ))}
          </Card>
        )}
        <Card title="Historial de compras" size="small">
          <Table size="small" rowKey="id" dataSource={historial} pagination={{ pageSize: 10 }}
            onRow={(c) => ({ onClick: () => navigate(`/compras/${c.id}`), style: { cursor: 'pointer' } })}
            columns={[
              { title: 'N°', dataIndex: 'id', width: 70 },
              { title: 'Fecha', dataIndex: 'fecha', render: formatearFecha },
              {
                title: 'Proveedor',
                dataIndex: 'proveedorNombre',
                render: (n: string, c) => <>{n}{c.deposito && <Tag color="cyan" style={{ marginLeft: 6 }}>Para el depósito</Tag>}</>,
              },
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
      <Modal open={eligiendo} title="Compra para el depósito" okText="Armar compra" cancelText="Volver"
        okButtonProps={{ disabled: proveedorDeposito == null }} confirmLoading={creando}
        onOk={crearDeposito} onCancel={() => setEligiendo(false)}>
        <Typography.Paragraph type="secondary">
          Para pedirle al proveedor productos que no vienen en la lista de la semana (o para tener stock). Cargás los
          productos a mano y, cuando llega la mercadería, todo entra al depósito.
        </Typography.Paragraph>
        <Select showSearch style={{ width: '100%' }} placeholder="Elegí el proveedor" loading={proveedores == null}
          value={proveedorDeposito} onChange={setProveedorDeposito}
          filterOption={(input, o) => normalizar(String(o?.label ?? '')).includes(normalizar(input))}
          options={(proveedores ?? []).map((p) => ({ value: p.id, label: p.nombre }))} />
      </Modal>
    </AppLayout>
  );
}
