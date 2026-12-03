import type { ReactNode } from 'react';
import { Card, Col, Flex, Row, Typography } from 'antd';
import {
  AuditOutlined, BankOutlined, DollarOutlined, FileExcelOutlined, InboxOutlined, SettingOutlined, ShopOutlined,
  ShoppingCartOutlined, ShoppingOutlined, TagsOutlined, TeamOutlined, UnorderedListOutlined, UserOutlined,
  AppstoreOutlined, BarChartOutlined, WalletOutlined, IdcardOutlined, SolutionOutlined,
} from '@ant-design/icons';
import { useNavigate } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { useAuth } from '../auth/AuthContext';
import { NAV_ITEMS } from '../layout/navItems';

interface Acceso {
  key: string;
  icono: ReactNode;
  descripcion: string;
}

/** Módulos agrupados por función. Quién ve cada uno sale de NAV_ITEMS (igual que el menú). */
const GRUPOS: { titulo: string; color: string; accesos: Acceso[] }[] = [
  {
    titulo: 'Ventas',
    color: '#1677ff',
    accesos: [
      { key: '/semana', icono: <UnorderedListOutlined />, descripcion: 'Productos y precios de esta semana' },
      { key: '/pedidos', icono: <ShoppingCartOutlined />, descripcion: 'Tomar y entregar pedidos' },
      { key: '/clientes', icono: <TeamOutlined />, descripcion: 'Fichas y cuenta corriente' },
      { key: '/cobros', icono: <DollarOutlined />, descripcion: 'Efectivo y transferencias' },
    ],
  },
  {
    titulo: 'Compras y depósito',
    color: '#52c41a',
    accesos: [
      { key: '/compras', icono: <ShoppingOutlined />, descripcion: 'Cerrar pedidos y comprar al mayorista' },
      { key: '/stock', icono: <InboxOutlined />, descripcion: 'Lo que hay en el depósito' },
      { key: '/listas', icono: <FileExcelOutlined />, descripcion: 'Cargar el Excel de cada semana' },
      { key: '/proveedores', icono: <ShopOutlined />, descripcion: 'Mayoristas' },
    ],
  },
  {
    titulo: 'Catálogo',
    color: '#fa8c16',
    accesos: [
      { key: '/productos', icono: <AppstoreOutlined />, descripcion: 'Nombres, márgenes y productos a revisar' },
      { key: '/categorias', icono: <TagsOutlined />, descripcion: 'Agrupar productos y su margen' },
    ],
  },
  {
    titulo: 'Administración',
    color: '#722ed1',
    accesos: [
      { key: '/gastos', icono: <WalletOutlined />, descripcion: 'Combustible, sueldos, alquiler y demás' },
      { key: '/empleados', icono: <IdcardOutlined />, descripcion: 'Pagos, lo que sacan del depósito y lo que deben' },
      { key: '/mi-cuenta', icono: <SolutionOutlined />, descripcion: 'Lo que te pagaron y lo que sacaste' },
      { key: '/reportes', icono: <BarChartOutlined />, descripcion: 'Gráficos de ventas, ganancia y qué conviene' },
      { key: '/cuentas', icono: <BankOutlined />, descripcion: 'Cuentas para transferencias y lo que nos deben o les debemos a los socios' },
      { key: '/configuracion', icono: <SettingOutlined />, descripcion: 'Margen general' },
      { key: '/auditoria', icono: <AuditOutlined />, descripcion: 'Quién hizo qué y cuándo' },
      { key: '/usuarios', icono: <UserOutlined />, descripcion: 'Usuarios y roles' },
    ],
  },
];

export function InicioPage() {
  const { usuario, hasRole } = useAuth();
  const navigate = useNavigate();

  const grupos = GRUPOS.map((g) => ({
    ...g,
    accesos: g.accesos.flatMap((a) => {
      const item = NAV_ITEMS.find((n) => n.key === a.key);
      return item && hasRole(...item.roles) ? [{ ...a, label: item.label }] : [];
    }),
  })).filter((g) => g.accesos.length > 0);

  return (
    <AppLayout>
      <Typography.Title level={3} style={{ marginTop: 0 }}>Hola, {usuario?.nombre}</Typography.Title>
      <Row gutter={[16, 16]}>
        {grupos.map((g) => (
          <Col key={g.titulo} xs={24} sm={12} xl={24 / Math.min(grupos.length, 4)}>
            <Typography.Title level={5} style={{ color: g.color, borderBottom: `2px solid ${g.color}`, paddingBottom: 4 }}>
              {g.titulo}
            </Typography.Title>
            <Flex vertical gap={12}>
              {g.accesos.map((a) => (
                <Card key={a.key} hoverable size="small" onClick={() => navigate(a.key)}
                  style={{ borderLeft: `4px solid ${g.color}` }}>
                  <Flex gap={12} align="center">
                    <span style={{ fontSize: 26, color: g.color }}>{a.icono}</span>
                    <div>
                      <Typography.Text strong style={{ fontSize: 16 }}>{a.label}</Typography.Text>
                      <div><Typography.Text type="secondary">{a.descripcion}</Typography.Text></div>
                    </div>
                  </Flex>
                </Card>
              ))}
            </Flex>
          </Col>
        ))}
      </Row>
    </AppLayout>
  );
}
