import { useState } from 'react';
import { Button, Card, Flex, Popconfirm, Tag, Typography, message } from 'antd';
import { Link } from 'react-router-dom';
import { aplicarNotaCredito, desaplicarNotaCredito } from '../api/compras';
import { mensajeDeError } from '../api/client';
import type { Compra, NotaCreditoProveedor } from '../types';
import { formatearFecha, formatearPesos } from '../utils/formato';
import { ItemMovil } from './ItemMovil';

/** Los productos de una nota, en una línea cada uno. */
export function DetalleNotaProveedor({ nota }: { nota: NotaCreditoProveedor }) {
  return (
    <Flex vertical gap={2}>
      {nota.items.map((i) => (
        <Typography.Text key={i.productoId} type="secondary" style={{ fontSize: 13 }}>
          {i.descripcion}{i.presentacion ? ` ${i.presentacion}` : ''} — {i.unidades} u. × {formatearPesos(i.precioUnitario)} = {formatearPesos(i.subtotal)}
        </Typography.Text>
      ))}
    </Flex>
  );
}

/**
 * Notas de crédito del proveedor en una compra: la que generó esta compra (lo cobrado y no mandado) y las de
 * compras anteriores que se aplican acá (se restan de lo que hay que pagarle).
 */
export function NotasCreditoCompra({ compra, onCambio }: { compra: Compra; onCambio: (c: Compra) => void }) {
  const [ocupado, setOcupado] = useState<number | null>(null);
  const propia = compra.notaCredito;
  const disponibles = compra.creditosDisponibles ?? [];
  const aplicadas = compra.notasAplicadas ?? [];
  if (compra.estado === 'BORRADOR' || (!propia && disponibles.length === 0 && aplicadas.length === 0)) return null;

  async function hacer(notaId: number, fn: () => Promise<Compra>, ok: string) {
    setOcupado(notaId);
    try {
      onCambio(await fn());
      message.success(ok);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo completar la acción'));
    } finally {
      setOcupado(null);
    }
  }

  const totalAplicado = aplicadas.reduce((s, n) => s + n.total, 0);

  return (
    <Card title="Notas de crédito del proveedor" size="small">
      {aplicadas.length > 0 && (
        <>
          <Typography.Title level={5} style={{ marginTop: 0 }}>Aplicadas en esta compra</Typography.Title>
          {aplicadas.map((n) => (
            <ItemMovil key={n.id}
              titulo={<>De la <Link to={`/compras/${n.compraId}`}>compra N° {n.compraId}</Link> — −{formatearPesos(n.total)}</>}
              detalle={<DetalleNotaProveedor nota={n} />}
              accion={
                <Popconfirm title="¿Desaplicar la nota?" description="Vuelve a quedar a favor para otra compra."
                  okText="Desaplicar" cancelText="Volver"
                  onConfirm={() => void hacer(n.id, () => desaplicarNotaCredito(compra.id, n.id), 'Nota desaplicada')}>
                  <Button size="small" loading={ocupado === n.id}>Desaplicar</Button>
                </Popconfirm>
              } />
          ))}
          <Flex gap={24} wrap style={{ margin: '8px 0 16px' }}>
            <span>Descontado: <b>−{formatearPesos(totalAplicado)}</b></span>
            {compra.totalAPagar != null && <span>Total a pagar: <b>{formatearPesos(compra.totalAPagar)}</b></span>}
          </Flex>
        </>
      )}

      {disponibles.length > 0 && (
        <>
          <Typography.Title level={5} style={{ marginTop: 0 }}>Crédito a favor para aplicar</Typography.Title>
          {disponibles.map((n) => (
            <ItemMovil key={n.id}
              titulo={<>De la <Link to={`/compras/${n.compraId}`}>compra N° {n.compraId}</Link> ({formatearFecha(n.fecha)}) — {formatearPesos(n.total)}</>}
              detalle={<DetalleNotaProveedor nota={n} />}
              accion={
                <Button size="small" type="primary" loading={ocupado === n.id}
                  onClick={() => void hacer(n.id, () => aplicarNotaCredito(compra.id, n.id), 'Nota aplicada: se descuenta de esta compra')}>
                  Aplicar
                </Button>
              } />
          ))}
        </>
      )}

      {propia && (
        <>
          <Typography.Title level={5} style={{ marginTop: disponibles.length || aplicadas.length ? 16 : 0 }}>
            Nota de esta compra (cobrado y no vino)
          </Typography.Title>
          <ItemMovil
            titulo={<>{formatearPesos(propia.total)}{' '}
              {propia.compraAplicadaId != null
                ? <Tag color="green">Aplicada en la <Link to={`/compras/${propia.compraAplicadaId}`}>compra N° {propia.compraAplicadaId}</Link></Tag>
                : <Tag color="gold">Pendiente: se aplica en la próxima compra a {compra.proveedorNombre}</Tag>}</>}
            detalle={<DetalleNotaProveedor nota={propia} />} />
        </>
      )}
    </Card>
  );
}
