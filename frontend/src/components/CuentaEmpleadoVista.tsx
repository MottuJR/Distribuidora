import { useState } from 'react';
import { Button, Col, Input, Modal, Row, Space, Statistic, Table, Tabs, Tag, Tooltip, Typography, message } from 'antd';
import { GiftOutlined, StopOutlined } from '@ant-design/icons';
import dayjs from 'dayjs';
import {
  ESTADOS_CONSUMO, anularConsumo, bonificarConsumo, type Consumo, type CuentaEmpleado,
} from '../api/empleados';
import { MEDIOS_GASTO, TIPOS_PAGO, type Gasto } from '../api/gastos';
import { mensajeDeError } from '../api/client';
import { ItemMovil } from './ItemMovil';
import { useEsCelular } from '../hooks/useEsCelular';
import { formatearPesos } from '../utils/formato';

interface Props {
  cuenta: CuentaEmpleado;
  /** Bonificar (solo dueño) y anular consumos pendientes. */
  puedeBonificar?: boolean;
  puedeAnular?: boolean;
  onCambio?: () => void;
}

const fecha = (f: string) => dayjs(f).format('DD/MM/YYYY');

/** Historial de un empleado: lo que se le pagó y lo que sacó del depósito. Lo ven el dueño y el propio empleado. */
export function CuentaEmpleadoVista({ cuenta, puedeBonificar, puedeAnular, onCambio }: Props) {
  const esCelular = useEsCelular();
  const [accion, setAccion] = useState<{ consumo: Consumo; tipo: 'bonificar' | 'anular' } | null>(null);
  const [motivo, setMotivo] = useState('');

  async function confirmar() {
    if (!accion) return;
    try {
      if (accion.tipo === 'bonificar') await bonificarConsumo(accion.consumo.id, motivo);
      else await anularConsumo(accion.consumo.id, motivo);
      message.success(accion.tipo === 'bonificar' ? 'Bonificado' : 'Anulado: volvió al depósito');
      setAccion(null);
      onCambio?.();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar'));
    }
  }

  const abrir = (consumo: Consumo, tipo: 'bonificar' | 'anular') => { setAccion({ consumo, tipo }); setMotivo(''); };

  const estado = (c: Consumo) => (
    <Tooltip title={[c.motivo, c.resueltoEl && `${fecha(c.resueltoEl)}${c.resueltoPor ? ' · ' + c.resueltoPor : ''}`].filter(Boolean).join(' — ') || undefined}>
      <Tag color={ESTADOS_CONSUMO[c.estado].color}>{ESTADOS_CONSUMO[c.estado].texto}</Tag>
    </Tooltip>
  );

  const acciones = (c: Consumo) => c.estado === 'PENDIENTE' && (puedeBonificar || puedeAnular) && (
    <Space size={0}>
      {puedeBonificar && <Tooltip title="Bonificar (se lo regalás)">
        <Button type="text" icon={<GiftOutlined />} onClick={(e) => { e.stopPropagation(); abrir(c, 'bonificar'); }} /></Tooltip>}
      {puedeAnular && <Tooltip title="Anular (fue un error, vuelve al depósito)">
        <Button type="text" danger icon={<StopOutlined />} onClick={(e) => { e.stopPropagation(); abrir(c, 'anular'); }} /></Tooltip>}
    </Space>
  );

  const tipoPago = (g: Gasto) => <Tag color={g.tipoPago === 'ADELANTO' ? 'gold' : 'green'}>{g.tipoPago ? TIPOS_PAGO[g.tipoPago] : ''}</Tag>;

  const pagos = esCelular ? (
    cuenta.pagos.length === 0 ? <Typography.Text type="secondary">Todavía no hay pagos</Typography.Text>
      : cuenta.pagos.map((g) => (
        <ItemMovil key={g.id} titulo={<>{tipoPago(g)} {fecha(g.fecha)} {g.anulado && <Tag color="red">Anulado</Tag>}</>}
          detalle={[g.descripcion, MEDIOS_GASTO[g.medio], g.descuentoConsumos > 0 && `−${formatearPesos(g.descuentoConsumos)} consumos, en mano ${formatearPesos(g.enMano)}`]
            .filter(Boolean).join(' · ')}
          accion={<Typography.Text strong delete={g.anulado}>{formatearPesos(g.monto)}</Typography.Text>} />
      ))
  ) : (
    <Table<Gasto> rowKey="id" size="small" dataSource={cuenta.pagos} pagination={{ pageSize: 20, hideOnSinglePage: true }}
      locale={{ emptyText: 'Todavía no hay pagos' }}
      columns={[
        { title: 'Fecha', dataIndex: 'fecha', render: fecha, width: 110 },
        { title: 'Qué', render: (_, g) => tipoPago(g), width: 100 },
        { title: 'Detalle', dataIndex: 'descripcion' },
        { title: 'Medio', render: (_, g) => MEDIOS_GASTO[g.medio] },
        {
          title: 'Monto', align: 'right', render: (_, g) => (
            <Typography.Text strong delete={g.anulado}>{formatearPesos(g.monto)}</Typography.Text>),
        },
        {
          title: 'Descontado', align: 'right',
          render: (_, g) => (g.descuentoConsumos > 0 ? `−${formatearPesos(g.descuentoConsumos)}` : ''),
        },
        { title: 'En mano', align: 'right', render: (_, g) => (g.anulado ? '' : formatearPesos(g.enMano)) },
        { render: (_, g) => g.anulado && <Tooltip title={g.motivoAnulacion}><Tag color="red">Anulado</Tag></Tooltip> },
      ]} />
  );

  const consumos = esCelular ? (
    cuenta.consumos.length === 0 ? <Typography.Text type="secondary">No sacó nada del depósito</Typography.Text>
      : cuenta.consumos.map((c) => (
        <ItemMovil key={c.id} titulo={<>{c.cantidad} × {c.productoNombre}</>}
          detalle={<>{fecha(c.fecha)} · {formatearPesos(c.total)} {estado(c)}</>}
          accion={acciones(c)} />
      ))
  ) : (
    <Table<Consumo> rowKey="id" size="small" dataSource={cuenta.consumos} pagination={{ pageSize: 20, hideOnSinglePage: true }}
      locale={{ emptyText: 'No sacó nada del depósito' }}
      columns={[
        { title: 'Fecha', dataIndex: 'fecha', render: fecha, width: 110 },
        { title: 'Producto', dataIndex: 'productoNombre' },
        { title: 'Cant.', dataIndex: 'cantidad', align: 'right', width: 70 },
        {
          title: 'Valor', align: 'right', render: (_, c) => (
            <Tooltip title={c.margen > 0 ? `Costo ${formatearPesos(c.costoUnitario)} + ${c.margen}%` : `Al costo: ${formatearPesos(c.costoUnitario)} c/u`}>
              <Typography.Text strong delete={c.estado === 'ANULADO'}>{formatearPesos(c.total)}</Typography.Text>
            </Tooltip>),
        },
        { title: 'Estado', render: (_, c) => estado(c) },
        { title: 'Anotó', dataIndex: 'registradoPor' },
        { width: 90, render: (_, c) => acciones(c) },
      ]} />
  );

  return (
    <>
      <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
        <Col xs={12} md={6}>
          <Statistic title="Lo que debe" value={formatearPesos(cuenta.empleado.totalPendiente)}
            styles={{ content: { color: cuenta.empleado.totalPendiente > 0 ? '#d46b08' : undefined } }} />
          <Typography.Text type="secondary">{cuenta.empleado.consumosPendientes} pendientes</Typography.Text>
        </Col>
        <Col xs={12} md={6}><Statistic title="Cobrado este mes" value={formatearPesos(cuenta.pagadoEsteMes)} /></Col>
        <Col xs={12} md={6}><Statistic title="Adelantos este mes" value={formatearPesos(cuenta.adelantosEsteMes)} /></Col>
        <Col xs={12} md={6}><Statistic title="Sacó este mes" value={formatearPesos(cuenta.consumidoEsteMes)} /></Col>
      </Row>
      <Tabs items={[
        { key: 'pagos', label: `Pagos (${cuenta.pagos.filter((g) => !g.anulado).length})`, children: pagos },
        { key: 'consumos', label: `Lo que sacó (${cuenta.consumos.length})`, children: consumos },
      ]} />

      <Modal open={accion != null} okText={accion?.tipo === 'bonificar' ? 'Bonificar' : 'Anular'} cancelText="Volver"
        okButtonProps={{ danger: accion?.tipo === 'anular', disabled: accion?.tipo === 'anular' && !motivo.trim() }}
        title={accion ? `${accion.tipo === 'bonificar' ? 'Bonificar' : 'Anular'}: ${accion.consumo.cantidad} × ${accion.consumo.productoNombre} (${formatearPesos(accion.consumo.total)})` : undefined}
        onOk={confirmar} onCancel={() => setAccion(null)}>
        <Typography.Paragraph type="secondary">
          {accion?.tipo === 'bonificar'
            ? 'Deja de deberlo: se lo regalás. Cuenta como gasto del negocio (al costo).'
            : 'Fue un error: la mercadería vuelve al depósito y deja de deberlo.'}
        </Typography.Paragraph>
        <Input.TextArea rows={2} maxLength={300} placeholder={accion?.tipo === 'bonificar' ? 'Motivo (opcional)' : 'Motivo'}
          value={motivo} onChange={(e) => setMotivo(e.target.value)} />
      </Modal>
    </>
  );
}
