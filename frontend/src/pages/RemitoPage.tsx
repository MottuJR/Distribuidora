import { useEffect, useState } from 'react';
import { Button, Checkbox, Flex, Spin, message } from 'antd';
import { PrinterOutlined } from '@ant-design/icons';
import { useParams } from 'react-router-dom';
import { obtenerPedido } from '../api/pedidos';
import { obtenerCliente } from '../api/clientes';
import { mensajeDeError } from '../api/client';
import type { Cliente, Pedido } from '../types';
import './remito.css';
import { useTema } from '../tema/TemaContext';
import { Remito } from '../components/Remito';

/** Remito imprimible de un pedido (se abre en otra pestaña, sin el menú). */
export function RemitoPage() {
  const { oscuro } = useTema();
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

  // En modo oscuro el remito sigue blanco, sobre un fondo gris en vez de negro.
  return (
    <div className={oscuro ? 'remito-fondo-oscuro' : undefined}>
    <div className="remito-pagina">
      <Flex className="no-imprimir" gap={16} align="center" style={{ marginBottom: 16 }}>
        <Button type="primary" icon={<PrinterOutlined />} onClick={() => window.print()}>Imprimir</Button>
        <Checkbox checked={conPrecios} onChange={(e) => setConPrecios(e.target.checked)}>Con precios</Checkbox>
      </Flex>

      <Remito pedido={pedido} cliente={cliente} conPrecios={conPrecios} />
    </div>
    </div>
  );
}
