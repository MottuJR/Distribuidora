import { useEffect, useState } from 'react';
import { Alert, Button, Flex, Input, Modal, Spin, message } from 'antd';
import { PrinterOutlined, StopOutlined } from '@ant-design/icons';
import { useParams } from 'react-router-dom';
import { anularNotaCredito, obtenerNotaCredito } from '../api/notasCredito';
import { mensajeDeError } from '../api/client';
import type { NotaCredito } from '../types';
import { formatearPesos } from '../utils/formato';
import './remito.css';
import { useTema } from '../tema/TemaContext';
import { LOGO, NOMBRE } from '../marca';

/** Nota de crédito imprimible (se abre en otra pestaña, sin el menú). Desde acá el dueño también la anula. */
export function NotaCreditoPage() {
  const { oscuro } = useTema();
  const { id } = useParams();
  const [nota, setNota] = useState<NotaCredito | null>(null);
  const [anulando, setAnulando] = useState(false);
  const [motivo, setMotivo] = useState('');
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    obtenerNotaCredito(Number(id))
      .then(setNota)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la nota de crédito')));
  }, [id]);

  async function anular() {
    if (!nota || !motivo.trim()) {
      message.warning('Contá por qué se anula');
      return;
    }
    setGuardando(true);
    try {
      setNota(await anularNotaCredito(nota.id, motivo.trim()));
      setAnulando(false);
      message.success('Nota anulada: el saldo del cliente se actualiza al recargar su cuenta');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo anular'));
    } finally {
      setGuardando(false);
    }
  }

  if (!nota) {
    return <Spin style={{ margin: 48 }} />;
  }

  const productos = nota.items.reduce((acc, i) => acc + i.subtotal, 0);

  return (
    <div className={oscuro ? 'remito-fondo-oscuro' : undefined}>
    <div className="remito-pagina">
      <Flex className="no-imprimir" gap={12} align="center" wrap style={{ marginBottom: 16 }}>
        <Button type="primary" icon={<PrinterOutlined />} onClick={() => window.print()}>Imprimir</Button>
        {!nota.anulada && <Button danger icon={<StopOutlined />} onClick={() => setAnulando(true)}>Anular</Button>}
      </Flex>
      {nota.anulada && (
        <Alert className="no-imprimir" type="error" showIcon style={{ marginBottom: 16 }}
          title={`Anulada${nota.motivoAnulacion ? `: ${nota.motivoAnulacion}` : ''}`} />
      )}

      <div className="remito">
        <header>
          <section className="remito-cliente">
            <div className="remito-cliente-nombre">CLIENTE: {nota.clienteNombre}</div>
            {nota.clienteDireccion && <div>DIRECCIÓN: {nota.clienteDireccion}</div>}
            <div>FECHA DE EMISIÓN: {new Date(nota.fecha).toLocaleDateString('es-AR')}</div>
            {nota.clienteCuit && <div>CUIT: {nota.clienteCuit}</div>}
            {nota.anulada && <div><strong>ANULADA</strong>{nota.motivoAnulacion ? `: ${nota.motivoAnulacion}` : ''}</div>}
            <div>MOTIVO: {nota.motivoEtiqueta}{nota.pedidoId ? ` (remito N° ${String(nota.pedidoId).padStart(8, '0')})` : ''}</div>
          </section>
          <div className="remito-derecha">
            <img src={LOGO} alt={`Distribuidora ${NOMBRE}`} className="remito-logo" />
            <div className="remito-numero">
              <div className="remito-x">X</div>
              <div>
                <strong>NOTA DE CRÉDITO N° {String(nota.id).padStart(8, '0')}</strong>
                <div className="remito-aviso">Documento no válido como factura</div>
              </div>
            </div>
          </div>
        </header>

        <table>
          <thead>
            <tr>
              <th>Unidades</th>
              <th>Descripción</th>
              <th className="num">Precio u.</th>
              <th className="num">Subtotal</th>
            </tr>
          </thead>
          <tbody>
            {nota.items.map((i) => (
              <tr key={i.clave}>
                <td className="num">{i.unidades}</td>
                <td>{i.descripcion}{i.presentacion ? ` ${i.presentacion}` : ''}</td>
                <td className="num">{formatearPesos(i.precioUnitario)}</td>
                <td className="num">{formatearPesos(i.subtotal)}</td>
              </tr>
            ))}
            {nota.montoLibre > 0 && (
              <tr>
                <td />
                <td>{nota.detalle ?? (nota.items.length > 0 ? 'Monto aparte' : nota.motivoEtiqueta)}</td>
                <td />
                <td className="num">{formatearPesos(nota.montoLibre)}</td>
              </tr>
            )}
          </tbody>
          <tfoot>
            <tr>
              <td colSpan={3} className="num"><strong>TOTAL A FAVOR DEL CLIENTE</strong></td>
              <td className="num"><strong>{formatearPesos(productos + nota.montoLibre)}</strong></td>
            </tr>
          </tfoot>
        </table>

        {nota.detalle && nota.items.length > 0 && <p><strong>Detalle:</strong> {nota.detalle}</p>}

        <footer>
          <div className="firma">Recibí conforme (firma y aclaración)</div>
        </footer>
      </div>
    </div>

    <Modal open={anulando} title={`Anular la nota de crédito N° ${nota.id}`} okText="Anular" okButtonProps={{ danger: true }}
      cancelText="Volver" confirmLoading={guardando} onOk={anular} onCancel={() => setAnulando(false)} destroyOnHidden>
      <p>Deja de bajarle la cuenta al cliente y vuelve a contar como vendido. Lo que había vuelto al depósito sale de nuevo.</p>
      <Input maxLength={300} placeholder="Por qué se anula" value={motivo} onChange={(e) => setMotivo(e.target.value)} />
    </Modal>
    </div>
  );
}
