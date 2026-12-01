import { Card, Typography } from 'antd';
import { AppLayout } from '../layout/AppLayout';
import { useAuth } from '../auth/AuthContext';

export function InicioPage() {
  const { usuario } = useAuth();
  return (
    <AppLayout>
      <Card>
        <Typography.Title level={3}>Hola, {usuario?.nombre}</Typography.Title>
        <Typography.Paragraph type="secondary">
          Desde el menú de arriba accedés a las secciones habilitadas para tu rol.
        </Typography.Paragraph>
      </Card>
    </AppLayout>
  );
}
