import { useEffect, useState } from 'react';
import { Alert, Button, Flex, Input, InputNumber, Modal, Select, Typography, Upload, message } from 'antd';
import { DeleteOutlined, PaperClipOutlined, PlusOutlined } from '@ant-design/icons';
import { adjuntarComprobante, listarCuentas, registrarCobro } from '../api/cobros';
import { mensajeDeError } from '../api/client';
import type { Cobro, CuentaDestino } from '../types';
import { formatearPesos } from '../utils/formato';

interface Transferencia {
  clave: number;
  cuentaDestinoId?: number;
  monto: number | null;
  archivo: File | null;
}

interface Props {
  abierto: boolean;
  cliente: { id: number; nombre: string } | null;
  pedidoId?: number | null;
  /** Saldo o total del pedido, para mostrar como referencia. */
  montoSugerido?: number;
  titulo?: string;
  textoCancelar?: string;
  onCerrar: () => void;
  onCobrado: (cobro: Cobro) => void;
}

/** Registrar un cobro: efectivo y/o una o más transferencias (cada una a una cuenta, con comprobante opcional). */
export function CobroModal({ abierto, cliente, pedidoId, montoSugerido, titulo, textoCancelar, onCerrar, onCobrado }: Props) {
  const [cuentas, setCuentas] = useState<CuentaDestino[]>([]);
  const [efectivo, setEfectivo] = useState<number | null>(null);
  const [transferencias, setTransferencias] = useState<Transferencia[]>([]);
  const [observaciones, setObservaciones] = useState('');
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    if (abierto) {
      setEfectivo(null);
      setTransferencias([]);
      setObservaciones('');
      listarCuentas().then((cs) => setCuentas(cs.filter((c) => c.activa))).catch(() => undefined);
    }
  }, [abierto]);

  const total = (efectivo ?? 0) + transferencias.reduce((s, t) => s + (t.monto ?? 0), 0);

  function cambiar(clave: number, cambios: Partial<Transferencia>) {
    setTransferencias((ts) => ts.map((t) => (t.clave === clave ? { ...t, ...cambios } : t)));
  }

  async function guardar() {
    if (!cliente) return;
    const validas = transferencias.filter((t) => (t.monto ?? 0) > 0);
    if (validas.some((t) => !t.cuentaDestinoId)) {
      message.warning('Elegí la cuenta de cada transferencia');
      return;
    }
    if (total <= 0) {
      message.warning('Cargá el monto cobrado');
      return;
    }
    setGuardando(true);
    try {
      const medios = [
        ...((efectivo ?? 0) > 0 ? [{ tipo: 'EFECTIVO' as const, monto: efectivo!, cuentaDestinoId: null }] : []),
        ...validas.map((t) => ({ tipo: 'TRANSFERENCIA' as const, monto: t.monto!, cuentaDestinoId: t.cuentaDestinoId! })),
      ];
      let cobro = await registrarCobro({
        clienteId: cliente.id,
        pedidoId: pedidoId ?? null,
        observaciones: observaciones.trim() || null,
        medios,
      });
      // Las transferencias vuelven en el mismo orden en que se mandaron (después del efectivo).
      const mediosTransferencia = cobro.medios.filter((m) => m.tipo === 'TRANSFERENCIA');
      for (let i = 0; i < validas.length; i++) {
        const archivo = validas[i].archivo;
        if (archivo && mediosTransferencia[i]) {
          try {
            cobro = await adjuntarComprobante(cobro.id, mediosTransferencia[i].id, archivo);
          } catch (err) {
            message.error(mensajeDeError(err, `No se pudo subir el comprobante ${archivo.name}`));
          }
        }
      }
      message.success(`Cobro de ${formatearPesos(cobro.total)} registrado`);
      onCobrado(cobro);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo registrar el cobro'));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <Modal
      open={abierto}
      title={titulo ?? (cliente ? `Cobrar a ${cliente.nombre}` : 'Cobrar')}
      onCancel={onCerrar}
      width={640}
      footer={[
        <Button key="cancelar" onClick={onCerrar}>{textoCancelar ?? 'Cancelar'}</Button>,
        <Button key="ok" type="primary" loading={guardando} onClick={guardar} disabled={total <= 0}>
          Registrar cobro de {formatearPesos(total)}
        </Button>,
      ]}
    >
      {montoSugerido != null && (
        <Alert style={{ marginBottom: 16 }} type="info" showIcon title={`A cobrar: ${formatearPesos(montoSugerido)}`}
          description="Lo que no se cobre queda en la cuenta corriente del cliente." />
      )}
      <Flex vertical gap={12}>
        <Flex align="center" gap={12}>
          <Typography.Text style={{ width: 110 }}>Efectivo</Typography.Text>
          <InputNumber min={0} precision={2} prefix="$" style={{ width: 200 }} value={efectivo} onChange={setEfectivo} />
          {montoSugerido != null && (
            <Button size="small" type="link" onClick={() => { setEfectivo(montoSugerido); setTransferencias([]); }}>
              Todo en efectivo
            </Button>
          )}
        </Flex>

        {transferencias.map((t) => (
          <Flex key={t.clave} align="center" gap={8} wrap>
            <Typography.Text style={{ width: 110 }}>Transferencia</Typography.Text>
            <Select placeholder="Cuenta" style={{ width: 180 }} value={t.cuentaDestinoId}
              onChange={(v) => cambiar(t.clave, { cuentaDestinoId: v })}
              options={cuentas.map((c) => ({ value: c.id, label: c.nombre }))}
              notFoundContent="El dueño tiene que cargar las cuentas" />
            <InputNumber min={0} precision={2} prefix="$" style={{ width: 150 }} value={t.monto}
              onChange={(v) => cambiar(t.clave, { monto: v })} />
            <Upload accept="image/*,application/pdf" maxCount={1} showUploadList={false}
              beforeUpload={(f) => { cambiar(t.clave, { archivo: f }); return false; }}>
              <Button icon={<PaperClipOutlined />} type={t.archivo ? 'primary' : 'default'} ghost={!!t.archivo}>
                {t.archivo ? t.archivo.name.slice(0, 14) : 'Comprobante'}
              </Button>
            </Upload>
            <Button type="text" danger icon={<DeleteOutlined />}
              onClick={() => setTransferencias((ts) => ts.filter((x) => x.clave !== t.clave))} />
          </Flex>
        ))}

        <Button icon={<PlusOutlined />} style={{ alignSelf: 'flex-start' }}
          onClick={() => setTransferencias((ts) => [...ts, { clave: Date.now(), monto: null, archivo: null }])}>
          Agregar transferencia
        </Button>

        <Input placeholder="Observaciones (opcional)" maxLength={500} value={observaciones}
          onChange={(e) => setObservaciones(e.target.value)} />

        <Typography.Title level={4} style={{ margin: 0, textAlign: 'right' }}>Total {formatearPesos(total)}</Typography.Title>
      </Flex>
    </Modal>
  );
}
