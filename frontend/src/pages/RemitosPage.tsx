import { useEffect, useState } from 'react';
import { Alert, Button, Checkbox, Flex, Progress, Typography, message } from 'antd';
import { PrinterOutlined } from '@ant-design/icons';
import { useSearchParams } from 'react-router-dom';
import { obtenerPedido } from '../api/pedidos';
import { obtenerCliente } from '../api/clientes';
import { mensajeDeError } from '../api/client';
import type { Cliente, Pedido } from '../types';
import { Remito } from '../components/Remito';
import { useTema } from '../tema/TemaContext';
import './remito.css';

/**
 * Varios remitos juntos para imprimirlos de una vez (o guardarlos en un solo PDF), cada uno en su hoja.
 * Los pedidos llegan en la URL: /pedidos/remitos?ids=1,2,3 (los que se veían en Pedidos con sus filtros).
 */
export function RemitosPage() {
  const { oscuro } = useTema();
  const [params] = useSearchParams();
  const [ids] = useState(() => (params.get('ids') ?? '').split(',').map(Number).filter((n) => n > 0));
  const [remitos, setRemitos] = useState<{ pedido: Pedido; cliente: Cliente }[]>([]);
  const [cargados, setCargados] = useState(0);
  const [listo, setListo] = useState(ids.length === 0);
  const [conPrecios, setConPrecios] = useState(true);

  useEffect(() => {
    let vivo = true;
    (async () => {
      const clientes = new Map<number, Promise<Cliente>>();
      const res: { pedido: Pedido; cliente: Cliente }[] = [];
      // De a 4 a la vez para no saturar el servidor con muchos pedidos.
      for (let i = 0; i < ids.length; i += 4) {
        const tanda = await Promise.all(ids.slice(i, i + 4).map(async (id) => {
          const pedido = await obtenerPedido(id);
          if (!clientes.has(pedido.clienteId)) clientes.set(pedido.clienteId, obtenerCliente(pedido.clienteId));
          return { pedido, cliente: await clientes.get(pedido.clienteId)! };
        }));
        res.push(...tanda);
        if (vivo) setCargados(res.length);
      }
      if (vivo) setRemitos(res);
    })()
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los pedidos')))
      .finally(() => vivo && setListo(true));
    return () => { vivo = false; };
  }, [ids]);

  return (
    <div className={oscuro ? 'remito-fondo-oscuro' : undefined}>
      <div className="remito-pagina">
        <Flex className="no-imprimir" gap={16} align="center" wrap style={{ marginBottom: 16 }}>
          <Button type="primary" icon={<PrinterOutlined />} disabled={!listo || remitos.length === 0} onClick={() => window.print()}>
            Imprimir {remitos.length > 0 ? `los ${remitos.length} remitos` : ''}
          </Button>
          <Checkbox checked={conPrecios} onChange={(e) => setConPrecios(e.target.checked)}>Con precios</Checkbox>
          <Typography.Text type="secondary" style={{ color: oscuro ? '#ddd' : undefined }}>
            Para un PDF con todos, elegí "Guardar como PDF" en la impresora.
          </Typography.Text>
        </Flex>
        {!listo && (
          <Progress className="no-imprimir" percent={Math.round((cargados / ids.length) * 100)}
            format={() => `${cargados} de ${ids.length}`} style={{ marginBottom: 16 }} />
        )}
        {listo && ids.length === 0 && <Alert type="info" showIcon title="No hay pedidos para imprimir." />}
        {remitos.map(({ pedido, cliente }) => (
          <div key={pedido.id} className="remito-hoja">
            <Remito pedido={pedido} cliente={cliente} conPrecios={conPrecios} />
          </div>
        ))}
      </div>
    </div>
  );
}
