import type { Cliente, Pedido } from '../types';
import { formatearPesos } from '../utils/formato';
import { formatearCantidad } from '../utils/cantidad';
import { LOGO, NOMBRE } from '../marca';
import '../pages/remito.css';

/** Un remito (la hoja que se imprime). Lo usan el remito de un pedido y la impresión de varios juntos. */
export function Remito({ pedido, cliente, conPrecios }: { pedido: Pedido; cliente: Cliente; conPrecios: boolean }) {
  return (
    <div className="remito">
      {/* Como el remito que usaba la distribuidora: cliente a la izquierda, logo a la derecha. */}
      <header>
        <section className="remito-cliente">
          <div className="remito-cliente-nombre">CLIENTE: {cliente.nombre}</div>
          {cliente.direccion && <div>DIRECCIÓN: {cliente.direccion}</div>}
          {cliente.localidad && <div>LOCALIDAD: {cliente.localidad}</div>}
          <div>FECHA DE EMISIÓN: {new Date(pedido.fecha).toLocaleDateString('es-AR')}</div>
          {cliente.telefono && <div>TELÉFONO: {cliente.telefono}</div>}
          {cliente.cuit && <div>CUIT: {cliente.cuit}</div>}
          <div>VENDEDOR: {pedido.vendedorNombre}</div>
        </section>
        <div className="remito-derecha">
          <img src={LOGO} alt={`Distribuidora ${NOMBRE}`} className="remito-logo" />
          <div className="remito-numero">
            <div className="remito-x">X</div>
            <div>
              <strong>REMITO N° {String(pedido.id).padStart(8, '0')}</strong>
              <div className="remito-aviso">Documento no válido como factura</div>
            </div>
          </div>
        </div>
      </header>

      <table>
        <thead>
          <tr>
            <th>Cantidad</th>
            <th>Total u.</th>
            <th>Descripción</th>
            {conPrecios && <th className="num">Precio u.</th>}
            {conPrecios && <th className="num">Desc.</th>}
            {conPrecios && <th className="num">Subtotal</th>}
          </tr>
        </thead>
        <tbody>
          {pedido.items.map((i) => (
            <tr key={i.id}>
              <td>{formatearCantidad(i.bultos, i.unidades)}</td>
              <td className="num">{i.cantidadTotal}</td>
              <td>{i.descripcion}{i.presentacion ? ` ${i.presentacion}` : ''}</td>
              {conPrecios && (
                <td className="num">{formatearPesos(i.descuentoPorcentaje > 0 ? (i.precioManual ?? i.precioLista) : i.precioUnitario)}</td>
              )}
              {conPrecios && <td className="num">{i.descuentoPorcentaje > 0 ? `${i.descuentoPorcentaje.toLocaleString('es-AR')}%` : '0'}</td>}
              {conPrecios && <td className="num">{formatearPesos(i.subtotal)}</td>}
            </tr>
          ))}
        </tbody>
        {conPrecios && (
          <tfoot>
            <tr>
              <td colSpan={5} className="num"><strong>TOTAL</strong></td>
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
  );
}
