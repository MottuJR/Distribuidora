import { useEffect, useState } from 'react';
import { Card, Spin, Typography, message } from 'antd';
import { AppLayout } from '../layout/AppLayout';
import { miCuenta, type CuentaEmpleado } from '../api/empleados';
import { mensajeDeError } from '../api/client';
import { CuentaEmpleadoVista } from '../components/CuentaEmpleadoVista';

/** Cada empleado ve lo que se le pagó y lo que sacó del depósito. */
export function MiCuentaPage() {
  const [cuenta, setCuenta] = useState<CuentaEmpleado | null>(null);

  useEffect(() => {
    miCuenta().then(setCuenta).catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar tu cuenta')));
  }, []);

  return (
    <AppLayout>
      <Card title="Mi cuenta">
        <Typography.Paragraph type="secondary">
          Lo que te pagaron (sueldos y adelantos) y lo que sacaste del depósito. Lo que dice "Lo debe" se te descuenta
          cuando te pagan, salvo que te lo bonifiquen.
        </Typography.Paragraph>
        {cuenta ? <CuentaEmpleadoVista cuenta={cuenta} /> : <Spin />}
      </Card>
    </AppLayout>
  );
}
