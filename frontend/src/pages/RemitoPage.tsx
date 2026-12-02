import { useEffect, useState } from 'react';
import { Button, Checkbox, Flex, Spin, message } from 'antd';
import { PrinterOutlined } from '@ant-design/icons';
import { useParams } from 'react-router-dom';
import { obtenerPedido } from '../api/pedidos';
import { obtenerCliente } from '../api/clientes';
import { mensajeDeError } from '../api/client';
import type { Cliente, Pedido } from '../types';
import { formatearPesos } from '../utils/formato';
import { formatearCantidad } from '../utils/cantidad';
import './remito.css';
import { NOMBRE } from '../marca';

/** Remito imprimible de un pedido (se abre en otra pestaña, sin el menú). */
export function RemitoPage() {
  const { id } = useParams();
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [cliente, setCliente] = useState<Cliente | null>(null);
  const [conPrecios, setConPrecios] = useState(true);

  useEffect(() => {
    obtenerPedido(Number(id))
      .then(async (p) => {
        setPedido(p);
        setCliente(await obtenerCliente(p.clienteId));
      })
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar el pedido')));
  }, [id]);

  if (!pedido || !cliente) {
    return <Spin style={{ margin: 48 }} />;
  }

  return (
    <div className="remito-pagina">
      <Flex className="no-imprimir" gap={16} align="center" style={{ marginBottom: 16 }}>
        <Button type="primary" icon={<PrinterOutlined />} onClick={() => window.print()}>Imprimir</Button>
        <Checkbox checked={conPrecios} onChange={(e) => setConPrecios(e.target.checked)}>Con precios</Checkbox>
      </Flex>

      <div className="remito">
        <header>
          <div>
            <h1>{NOMBRE}</h1>
          </div>
          <div className="remito-numero">
            <div className="remito-x">X</div>
            <div>
              <strong>REMITO N° {String(pedido.id).padStart(8, '0')}</strong>
              <div>Fecha: {new Date(pedido.fecha).toLocaleDateString('es-AR')}</div>
              <div className="remito-aviso">Documento no válido como factura</div>
            </div>
          </div>
        </header>

        <section className="remito-cliente">
          <div><strong>Cliente:</strong> {cliente.nombre}</div>
          {cliente.direccion && <div><strong>Dirección:</strong> {[cliente.direccion, cliente.localidad].filter(Boolean).join(', ')}</div>}
          {cliente.telefono && <div><strong>Teléfono:</strong> {cliente.telefono}</div>}
          {cliente.cuit && <div><strong>CUIT:</strong> {cliente.cuit}</div>}
          <div><strong>Vendedor:</strong> {pedido.vendedorNombre}</div>
        </section>

        <table>
          <thead>
            <tr>
              <th>Cantidad</th>
              <th>Total u.</th>
              <th>Descripción</th>
              {conPrecios && <th className="num">Precio u.</th>}
              {conPrecios && <th className="num">Subtotal</th>}
            </tr>
          </thead>
          <tbody>
            {pedido.items.map((i) => (
              <tr key={i.id}>
                <td>{formatearCantidad(i.bultos, i.unidades)}</td>
                <td className="num">{i.cantidadTotal}</td>
                <td>{i.descripcion}{i.presentacion ? ` ${i.presentacion}` : ''}</td>
                {conPrecios && <td className="num">{formatearPesos(i.precioUnitario)}</td>}
                {conPrecios && <td className="num">{formatearPesos(i.subtotal)}</td>}
              </tr>
            ))}
          </tbody>
          {conPrecios && (
            <tfoot>
              <tr>
                <td colSpan={4} className="num"><strong>TOTAL</strong></td>
                <td className="num"><strong>{formatearPesos(pedido.total)}</strong></td>
              </tr>
            </tfoot>
          )}
        </table>

        {pedido.faltantes.length > 0 && (
          <p>
            <strong>No vino del proveedor (no se cobra):</strong>{' '}
            {pedido.faltantes.map((f) => `${f.descripcion}${f.presentacion ? ` ${f.presentacion}` : ''} × ${f.unidades} u.`).join(' · ')}
          </p>
        )}

        {pedido.observaciones && <p><strong>Observaciones:</strong> {pedido.observaciones}</p>}

        <footer>
          <div className="firma">Recibí conforme (firma y aclaración)</div>
        </footer>
      </div>
    </div>
  );
}
