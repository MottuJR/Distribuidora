import { Button, Card, Table, Tag, Typography } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { useNavigate } from 'react-router-dom';
import type { BultoConsolidado, QuienPidio } from '../types';
import { formatearCantidad } from '../utils/cantidad';
import { useEsCelular } from '../hooks/useEsCelular';
import { ItemMovil } from './ItemMovil';

interface Props {
  filas: BultoConsolidado[];
  cargando?: boolean;
  titulo?: string;
  /** Si viene, muestra el botón "Completar" (suma al pedido actual las unidades que faltan). */
  onCompletar?: (fila: BultoConsolidado) => void;
}

/**
 * Productos de la semana cuyo total pedido (entre todos los clientes) no completa el bulto.
 * Arriba los que están más cerca de cerrarse: son los más fáciles de completar.
 */
export function BultosAbiertos({ filas, cargando, titulo, onCompletar }: Props) {
  const esCelular = useEsCelular();
  const navigate = useNavigate();
  // Quién pidió (ej. "Graciela 6 u."): cada uno lleva a su pedido.
  const quienes = (f: BultoConsolidado) => (f.quienes ?? []).map((q: QuienPidio, i) => (
    <span key={q.pedidoId}>
      {i > 0 && ' · '}
      <Typography.Link onClick={(e) => { e.stopPropagation(); navigate(`/pedidos/${q.pedidoId}`); }}>
        {q.clienteNombre}
      </Typography.Link>{' '}
      {q.bultos > 0 ? formatearCantidad(q.bultos, q.unidades) : `${q.unidades} u.`}
    </span>
  ));
  const abiertos = filas
    .filter((f) => f.faltanParaCerrar > 0)
    .sort((a, b) => a.faltanParaCerrar - b.faltanParaCerrar || a.nombre.localeCompare(b.nombre));

  const columnas: ColumnsType<BultoConsolidado> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (n: string, f) => (
        <>
          <div>{n}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[f.presentacion, f.proveedorNombre, `bulto x ${f.unidadesPorBulto}`].filter(Boolean).join(' · ')}
          </Typography.Text>
          {f.quienes?.length > 0 && <div style={{ fontSize: 12 }}>Pidieron: {quienes(f)}</div>}
        </>
      ),
    },
    { title: 'Pedido en la semana', align: 'right', render: (_, f) => `${f.unidadesPedidas} u.` },
    {
      title: 'En bultos',
      render: (_, f) =>
        f.bultosCompletos > 0
          ? `${formatearCantidad(f.bultosCompletos, 0)} + ${f.unidadesSueltas} u. sueltas`
          : `${f.unidadesSueltas} u. sueltas (ningún bulto completo)`,
    },
    {
      title: 'Faltan para cerrar',
      dataIndex: 'faltanParaCerrar',
      align: 'right',
      render: (v: number, f) => <Tag color={v <= f.unidadesPorBulto / 4 ? 'green' : v <= f.unidadesPorBulto / 2 ? 'gold' : 'default'}>{v} u.</Tag>,
    },
    { title: 'Pedidos', dataIndex: 'cantidadPedidos', align: 'right', width: 80 },
  ];
  if (onCompletar) {
    columnas.push({
      width: 120,
      render: (_, f) =>
        f.pedidosCerrados ? (
          <Tag>Pedidos cerrados</Tag>
        ) : (
          <Button size="small" icon={<PlusOutlined />} onClick={() => onCompletar(f)}>Completar</Button>
        ),
    });
  }

  return (
    <Card
      size="small"
      title={`${titulo ?? 'Bultos abiertos de la semana'} (${abiertos.length})`}
      extra={!esCelular && <Typography.Text type="secondary">Lo pedido por todos los clientes que no completa un bulto</Typography.Text>}
    >
      {esCelular ? (
        abiertos.length === 0 ? <Typography.Text type="secondary">Todos los bultos pedidos esta semana están completos</Typography.Text>
          : abiertos.map((f) => (
            <ItemMovil key={f.itemListaId} titulo={f.nombre}
              detalle={<>{[f.presentacion, f.proveedorNombre, `bulto x ${f.unidadesPorBulto}`].filter(Boolean).join(' · ')}<br />
                Pedido {f.unidadesPedidas} u. en {f.cantidadPedidos} {f.cantidadPedidos === 1 ? 'pedido' : 'pedidos'} ·{' '}
                <Typography.Text type="warning">faltan {f.faltanParaCerrar} u.</Typography.Text>
                {f.quienes?.length > 0 && <><br />Pidieron: {quienes(f)}</>}</>}
              accion={onCompletar && (f.pedidosCerrados ? <Tag>Cerrado</Tag>
                : <Button icon={<PlusOutlined />} onClick={() => onCompletar(f)}>{f.faltanParaCerrar}</Button>)} />
          ))
      ) : (
      <Table size="small" columns={columnas} dataSource={abiertos} rowKey="itemListaId" loading={cargando}
        pagination={{ pageSize: 10, hideOnSinglePage: true }}
        locale={{ emptyText: 'Todos los bultos pedidos esta semana están completos' }} />
      )}
    </Card>
  );
}
