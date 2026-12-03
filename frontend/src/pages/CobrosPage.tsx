import { useCallback, useEffect, useMemo, useState } from 'react';
import { Button, Card, DatePicker, Flex, Input, Modal, Select, Space, Statistic, Table, Tag, Tooltip, Typography, message } from 'antd';
import { PaperClipOutlined, StopOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import dayjs, { type Dayjs } from 'dayjs';
import { AppLayout } from '../layout/AppLayout';
import { abrirComprobante, anularCobro, buscarCobros } from '../api/cobros';
import { listarClientes } from '../api/clientes';
import { mensajeDeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { Cliente, Cobro } from '../types';
import { formatearFecha, formatearPesos } from '../utils/formato';

export function CobrosPage() {
  const { hasRole } = useAuth();
  const esDueno = hasRole('DUENO');
  const [cobros, setCobros] = useState<Cobro[]>([]);
  const [clientes, setClientes] = useState<Cliente[]>([]);
  const [cargando, setCargando] = useState(true);
  const [clienteId, setClienteId] = useState<number>();
  const [rango, setRango] = useState<[Dayjs, Dayjs] | null>([dayjs().startOf('week'), dayjs()]);
  const [anulando, setAnulando] = useState<Cobro | null>(null);
  const [motivo, setMotivo] = useState('');

  const cargar = useCallback(() => {
    setCargando(true);
    buscarCobros({ clienteId, desde: rango?.[0].format('YYYY-MM-DD'), hasta: rango?.[1].format('YYYY-MM-DD') })
      .then(setCobros)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los cobros')))
      .finally(() => setCargando(false));
  }, [clienteId, rango]);

  useEffect(cargar, [cargar]);
  useEffect(() => {
    listarClientes().then(setClientes).catch(() => undefined);
  }, []);

  // Totales del período por efectivo y por cuenta (sin los anulados).
  const totales = useMemo(() => {
    const porDestino = new Map<string, number>();
    for (const c of cobros.filter((x) => !x.anulado)) {
      for (const m of c.medios) {
        const clave = m.tipo === 'EFECTIVO' ? 'Efectivo' : m.cuentaDestinoNombre ?? 'Transferencia';
        porDestino.set(clave, (porDestino.get(clave) ?? 0) + m.monto);
      }
    }
    return [...porDestino.entries()].sort((a, b) => b[1] - a[1]);
  }, [cobros]);
  const totalGeneral = totales.reduce((s, [, v]) => s + v, 0);

  async function confirmarAnulacion() {
    if (!anulando || !motivo.trim()) return;
    try {
      await anularCobro(anulando.id, motivo.trim());
      message.success('Cobro anulado');
      setAnulando(null);
      cargar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo anular el cobro'));
    }
  }

  const columnas: ColumnsType<Cobro> = [
    { title: 'N°', dataIndex: 'id', width: 70 },
    { title: 'Fecha', dataIndex: 'fecha', render: formatearFecha },
    { title: 'Cliente', dataIndex: 'clienteNombre' },
    { title: 'Pedido', dataIndex: 'pedidoId', render: (v) => (v ? `N° ${v}` : '—') },
    { title: 'Cobró', dataIndex: 'usuarioNombre' },
    {
      title: 'Cómo pagó',
      render: (_, c) => (
        <Flex vertical gap={2}>
          {c.medios.map((m) => (
            <span key={m.id}>
              {m.tipo === 'EFECTIVO' ? 'Efectivo' : `Transf. ${m.cuentaDestinoNombre}`}: {formatearPesos(m.monto)}{' '}
              {m.comprobanteId && (
                <Tooltip title="Ver comprobante">
                  <Button size="small" type="link" icon={<PaperClipOutlined />}
                    onClick={() => abrirComprobante(m.comprobanteId!).catch(() => message.error('No se pudo abrir el comprobante'))} />
                </Tooltip>
              )}
            </span>
          ))}
        </Flex>
      ),
    },
    {
      title: 'Total',
      dataIndex: 'total',
      align: 'right',
      render: (t: number, c) => (c.anulado ? <Typography.Text delete>{formatearPesos(t)}</Typography.Text> : <b>{formatearPesos(t)}</b>),
    },
    {
      title: 'Estado',
      render: (_, c) =>
        c.anulado ? (
          <Tooltip title={`${c.motivoAnulacion} — ${c.anuladoPorNombre}, ${formatearFecha(c.fechaAnulacion)}`}>
            <Tag color="red">Anulado</Tag>
          </Tooltip>
        ) : (
          <Tag color="green">Válido</Tag>
        ),
    },
    {
      width: 60,
      render: (_, c) =>
        esDueno && !c.anulado && (
          <Tooltip title="Anular">
            <Button type="text" danger icon={<StopOutlined />} onClick={() => { setAnulando(c); setMotivo(''); }} />
          </Tooltip>
        ),
    },
  ];

  return (
    <AppLayout>
      <Card title="Cobros">
        <Flex gap={12} wrap style={{ marginBottom: 16 }}>
          <DatePicker.RangePicker value={rango} format="DD/MM/YYYY"
            onChange={(v) => setRango(v && v[0] && v[1] ? [v[0], v[1]] : null)} />
          <Select allowClear showSearch optionFilterProp="label" placeholder="Cliente" style={{ width: 240 }}
            value={clienteId} onChange={setClienteId} options={clientes.map((c) => ({ value: c.id, label: c.nombre }))} />
        </Flex>
        {/* Los totales del período (efectivo, por cuenta) son para el dueño; el vendedor ve solo sus cobros. */}
        {esDueno && <Space size={40} wrap style={{ marginBottom: 16 }}>
          <Statistic title="Total cobrado" value={formatearPesos(totalGeneral)} />
          {totales.map(([destino, monto]) => (
            <Statistic key={destino} title={destino} value={formatearPesos(monto)} />
          ))}
        </Space>}
        <Table columns={columnas} dataSource={cobros} rowKey="id" loading={cargando} pagination={{ pageSize: 50 }} />
      </Card>
      <Modal title={anulando && `Anular cobro N° ${anulando.id} (${formatearPesos(anulando.total)})`} open={anulando != null}
        onCancel={() => setAnulando(null)} onOk={confirmarAnulacion} okText="Anular" okButtonProps={{ danger: true, disabled: !motivo.trim() }}>
        <Typography.Paragraph type="secondary">
          El cobro no se borra: queda registrado como anulado y deja de descontar del saldo del cliente.
        </Typography.Paragraph>
        <Input.TextArea rows={2} maxLength={300} placeholder="Motivo" value={motivo} onChange={(e) => setMotivo(e.target.value)} />
      </Modal>
    </AppLayout>
  );
}
