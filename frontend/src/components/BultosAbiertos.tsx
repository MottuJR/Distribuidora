import { Button, Card, Table, Tag, Typography } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import type { BultoConsolidado } from '../types';
import { formatearCantidad } from '../utils/cantidad';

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
      extra={<Typography.Text type="secondary">Lo pedido por todos los clientes que no completa un bulto</Typography.Text>}
    >
      <Table size="small" columns={columnas} dataSource={abiertos} rowKey="itemListaId" loading={cargando}
        pagination={{ pageSize: 10, hideOnSinglePage: true }}
        locale={{ emptyText: 'Todos los bultos pedidos esta semana están completos' }} />
    </Card>
  );
}
