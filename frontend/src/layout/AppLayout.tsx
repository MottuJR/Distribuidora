import { useState, type ReactNode } from 'react';
import { Button, Drawer, Flex, Layout, Menu, Tag, Typography } from 'antd';
import { LogoutOutlined, MenuOutlined } from '@ant-design/icons';
import { useEsCelular } from '../hooks/useEsCelular';
import { useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { NAV_ITEMS } from './navItems';
import { ROLES } from '../types';

export function AppLayout({ children }: { children: ReactNode }) {
  const { usuario, logout, hasRole } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const esCelular = useEsCelular();
  const [menuAbierto, setMenuAbierto] = useState(false);

  const items = NAV_ITEMS.filter((item) => hasRole(...item.roles)).map((item) => ({
    key: item.key,
    label: item.label,
  }));

  const rol = ROLES.find((r) => r.value === usuario?.rol)?.label ?? usuario?.rol;

  // En el celular: barra corta con botón de menú (panel lateral con todos los módulos).
  if (esCelular) {
    return (
      <Layout style={{ minHeight: '100%' }}>
        <Layout.Header style={{ display: 'flex', alignItems: 'center', gap: 8, background: '#1677ff', padding: '0 8px',
          position: 'sticky', top: 0, zIndex: 10, height: 52, lineHeight: '52px' }}>
          <Button type="text" size="large" aria-label="Menú" icon={<MenuOutlined style={{ color: 'white', fontSize: 20 }} />}
            onClick={() => setMenuAbierto(true)} />
          <Typography.Title level={5} style={{ color: 'white', margin: 0, flex: 1, whiteSpace: 'nowrap', overflow: 'hidden',
            textOverflow: 'ellipsis' }}>
            {NAV_ITEMS.find((i) => location.pathname === i.key || location.pathname.startsWith(i.key + '/'))?.label ?? 'Distribuidora'}
          </Typography.Title>
        </Layout.Header>
        <Drawer open={menuAbierto} placement="left" size={280} onClose={() => setMenuAbierto(false)}
          title={<><div>{usuario?.nombre}</div><Tag color="blue">{rol}</Tag></>}
          styles={{ body: { padding: 0 } }}
          footer={<Button block icon={<LogoutOutlined />} onClick={logout}>Salir</Button>}>
          <Menu mode="inline" selectedKeys={[location.pathname]} items={items} style={{ borderInlineEnd: 0, fontSize: 16 }}
            onClick={(e) => { setMenuAbierto(false); navigate(e.key); }} />
        </Drawer>
        <Layout.Content style={{ padding: 8 }}>{children}</Layout.Content>
      </Layout>
    );
  }

  return (
    <Layout style={{ minHeight: '100%' }}>
      <Layout.Header style={{ display: 'flex', alignItems: 'center', gap: 24, background: '#1677ff' }}>
        <Typography.Title level={4} style={{ color: 'white', margin: 0, whiteSpace: 'nowrap' }}>
          Distribuidora
        </Typography.Title>

        {/* El menú nunca esconde módulos detrás de un "..." (con DUENO viendo los 14, ese
            colapso automático de antd escondía algunos y a veces dejaba de poder abrirlo). En
            vez de eso, el que scrollea horizontalmente es este contenedor — el Menu de adentro
            se renderiza siempre completo (minWidth: max-content), así todos los módulos quedan
            siempre clickeables, aunque haga falta deslizar para verlos. */}
        <div className="menu-scroll" style={{ flex: 1, minWidth: 0, overflowX: 'auto' }}>
          <Menu
            theme="dark"
            mode="horizontal"
            selectedKeys={[location.pathname]}
            items={items}
            onClick={(e) => navigate(e.key)}
            style={{ minWidth: 'max-content', background: 'transparent' }}
          />
        </div>

        <Flex align="center" gap={12}>
          <Tag color="blue">{rol}</Tag>
          <Typography.Text style={{ color: 'white' }}>{usuario?.nombre}</Typography.Text>
          <Button icon={<LogoutOutlined />} onClick={logout}>
            Salir
          </Button>
        </Flex>
      </Layout.Header>

      <Layout.Content style={{ padding: 24 }}>{children}</Layout.Content>
    </Layout>
  );
}
