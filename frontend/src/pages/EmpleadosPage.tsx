import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Drawer, Flex, InputNumber, Space, Spin, Table, Tag, Tooltip, Typography, message } from 'antd';
import { DollarOutlined, PlusOutlined } from '@ant-design/icons';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import {
  actualizarMargenEmpleado, cuentaDeEmpleado, listarEmpleados, type CuentaEmpleado, type Empleado,
} from '../api/empleados';
import { mensajeDeError } from '../api/client';
import { CuentaEmpleadoVista } from '../components/CuentaEmpleadoVista';
import { ConsumoModal } from '../components/ConsumoModal';
import { ItemMovil } from '../components/ItemMovil';
import { useEsCelular } from '../hooks/useEsCelular';
import { ROLES } from '../types';
import { formatearPesos } from '../utils/formato';

const nombreRol = (rol: string) => ROLES.find((r) => r.value === rol)?.label ?? rol;

/** Empleados: lo que se les pagó, lo que sacaron del depósito y lo que deben. */
export function EmpleadosPage() {
  const esCelular = useEsCelular();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const [empleados, setEmpleados] = useState<Empleado[]>([]);
  const [cargando, setCargando] = useState(true);
  const [abierto, setAbierto] = useState<number | null>(null);
  const [cuenta, setCuenta] = useState<CuentaEmpleado | null>(null);
  const [anotando, setAnotando] = useState(false);
  const [margen, setMargen] = useState<number | null>(null);

  const cargar = useCallback(() => {
    setCargando(true);
    listarEmpleados()
      .then(setEmpleados)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los empleados')))
      .finally(() => setCargando(false));
  }, []);
  useEffect(cargar, [cargar]);

  const cargarCuenta = useCallback((id: number) => {
    cuentaDeEmpleado(id)
      .then((c) => { setCuenta(c); setMargen(c.empleado.margenConsumo); })
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la cuenta')));
  }, []);

  function ver(id: number) {
    setCuenta(null);
    setAbierto(id);
    cargarCuenta(id);
  }

  // Desde Usuarios: /empleados?ver=ID abre la ficha.
  useEffect(() => {
    const id = Number(params.get('ver'));
    if (!id) return;
    setParams({}, { replace: true });
    ver(id);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [params]);

  function refrescar() {
    if (abierto) cargarCuenta(abierto);
    cargar();
  }

  async function guardarMargen() {
    if (!abierto || margen == null) return;
    try {
      await actualizarMargenEmpleado(abierto, margen);
      message.success('Margen guardado: se aplica a lo próximo que saque');
      refrescar();
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el margen'));
    }
  }

  const debe = (e: Empleado) => (e.totalPendiente > 0
    ? <Typography.Text strong style={{ color: '#d46b08' }}>{formatearPesos(e.totalPendiente)}</Typography.Text>
    : <Typography.Text type="secondary">—</Typography.Text>);

  const empleadoAbierto = cuenta?.empleado ?? empleados.find((e) => e.id === abierto);

  return (
    <AppLayout>
      <Card title="Empleados" extra={<Button icon={<PlusOutlined />} onClick={() => { setAbierto(null); setAnotando(true); }}>Anotar lo que sacó</Button>}>
        <Typography.Paragraph type="secondary">
          Lo que se le paga a cada uno (sueldos y adelantos, desde Gastos) y lo que saca del depósito. Lo que saca queda
          anotado hasta que decidís si se lo descontás al pagarle o se lo bonificás. Cada uno lo ve en "Mi cuenta".
        </Typography.Paragraph>
        {esCelular ? (
          cargando ? <Spin /> : empleados.map((e) => (
            <ItemMovil key={e.id} onClick={() => ver(e.id)}
              titulo={<>{e.nombre} {!e.activo && <Tag>Inactivo</Tag>}</>}
              detalle={`${nombreRol(e.rol)}${e.consumosPendientes ? ` · ${e.consumosPendientes} cosas sin resolver` : ''}`}
              accion={debe(e)} />
          ))
        ) : (
          <Table<Empleado> rowKey="id" dataSource={empleados} loading={cargando} pagination={false}
            onRow={(e) => ({ onClick: () => ver(e.id), style: { cursor: 'pointer' } })}
            columns={[
              { title: 'Nombre', render: (_, e) => <>{e.nombre} {!e.activo && <Tag>Inactivo</Tag>}</> },
              { title: 'Rol', render: (_, e) => nombreRol(e.rol) },
              { title: 'Lo que saca', render: (_, e) => (e.margenConsumo > 0 ? `Costo + ${e.margenConsumo}%` : 'Al costo') },
              { title: 'Sin resolver', dataIndex: 'consumosPendientes', align: 'right' },
              { title: 'Lo que debe', align: 'right', render: (_, e) => debe(e) },
            ]} />
        )}
      </Card>

      <Drawer open={abierto != null} onClose={() => setAbierto(null)} size={esCelular ? '100%' : 900}
        title={empleadoAbierto?.nombre}
        extra={abierto && (
          <Space wrap>
            <Button icon={<PlusOutlined />} onClick={() => setAnotando(true)}>{esCelular ? 'Sacó' : 'Anotar lo que sacó'}</Button>
            <Button type="primary" icon={<DollarOutlined />} onClick={() => navigate(`/gastos?pagar=${abierto}`)}>Pagar</Button>
          </Space>
        )}>
        {!cuenta ? <Spin /> : (
          <>
            <CuentaEmpleadoVista cuenta={cuenta} puedeBonificar puedeAnular onCambio={refrescar} />
            <Flex gap={8} align="center" wrap style={{ marginTop: 24 }}>
              <Typography.Text>Lo que saca se le cobra al costo +</Typography.Text>
              <InputNumber min={0} max={1000} precision={2} suffix="%" value={margen} onChange={setMargen} style={{ width: 110 }} />
              <Tooltip title="Se aplica a lo que saque de ahora en adelante">
                <Button disabled={margen === cuenta.empleado.margenConsumo} onClick={guardarMargen}>Guardar</Button>
              </Tooltip>
            </Flex>
          </>
        )}
      </Drawer>

      <ConsumoModal open={anotando} empleadoId={abierto ?? undefined} onCerrar={() => setAnotando(false)}
        onRegistrado={() => { setAnotando(false); refrescar(); }} />
    </AppLayout>
  );
}
