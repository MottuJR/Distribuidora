import { useState, type ReactNode } from 'react';
import { Button, Drawer, Dropdown, Flex, Layout, Menu, Tag, Tooltip, Typography } from 'antd';
import { DownOutlined, LogoutOutlined, MenuOutlined, MoonOutlined, SunOutlined, UserOutlined } from '@ant-design/icons';
import { useTema } from '../tema/TemaContext';
import { useEsCelular } from '../hooks/useEsCelular';
import { useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { NAV_ITEMS } from './navItems';
import { ROLES } from '../types';
import { COLOR_BARRA, LOGO_ICONO_BLANCO, NOMBRE } from '../marca';

export function AppLayout({ children }: { children: ReactNode }) {
  const { usuario, logout, hasRole } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const esCelular = useEsCelular();
  const [menuAbierto, setMenuAbierto] = useState(false);
  const { oscuro, setModo } = useTema();
  const items = NAV_ITEMS.filter((item) => hasRole(...item.roles)).map((item) => ({
    key: item.key,
    label: item.label,
  }));

  const rol = ROLES.find((r) => r.value === usuario?.rol)?.label ?? usuario?.rol;

  // Usuario: un solo botón con el nombre que despliega el rol, el modo claro/oscuro (queda guardado
  // en este dispositivo) y Salir, en vez de tenerlos sueltos en la barra.
  const menuUsuario = (
    <Dropdown trigger={['click']} placement="bottomRight" menu={{
      items: [
        { key: 'quien', disabled: true, style: { cursor: 'default' },
          label: <div><Typography.Text strong>{usuario?.nombre}</Typography.Text><br /><Tag color="blue" style={{ marginTop: 4 }}>{rol}</Tag></div> },
        { type: 'divider' },
        { key: 'tema', icon: oscuro ? <SunOutlined /> : <MoonOutlined />, label: oscuro ? 'Modo claro' : 'Modo oscuro',
          onClick: () => setModo(oscuro ? 'claro' : 'oscuro') },
        { key: 'salir', icon: <LogoutOutlined />, label: 'Salir', danger: true, onClick: logout },
      ],
    }}>
      <Button type="text" aria-label="Usuario" style={{ color: 'white', paddingInline: 8 }} icon={<UserOutlined style={{ fontSize: 18 }} />}>
        {!esCelular && <>{usuario?.nombre} <DownOutlined style={{ fontSize: 10 }} /></>}
      </Button>
    </Dropdown>
  );

  // En el celular: barra corta con botón de menú (panel lateral con todos los módulos).
  if (esCelular) {
    return (
      <Layout style={{ minHeight: '100%' }}>
        <Layout.Header style={{ display: 'flex', alignItems: 'center', gap: 8, background: COLOR_BARRA, padding: '0 8px',
          position: 'sticky', top: 0, zIndex: 10, height: 52, lineHeight: '52px' }}>
          <Button type="text" size="large" aria-label="Menú" icon={<MenuOutlined style={{ color: 'white', fontSize: 20 }} />}
            onClick={() => setMenuAbierto(true)} />
          <Flex align="center" gap={6} style={{ cursor: 'pointer' }} onClick={() => navigate('/inicio')}>
            <img src={LOGO_ICONO_BLANCO} alt="" style={{ height: 34, display: 'block' }} />
            <Typography.Title level={4} style={{ color: 'white', margin: 0, whiteSpace: 'nowrap', fontFamily: 'Georgia, serif' }}>
              {NOMBRE}
            </Typography.Title>
          </Flex>
          <Typography.Text style={{ color: 'rgba(255,255,255,0.85)', flex: 1, whiteSpace: 'nowrap', overflow: 'hidden',
            textOverflow: 'ellipsis' }}>
            {location.pathname === '/inicio' ? '' : NAV_ITEMS.find((i) => location.pathname === i.key || location.pathname.startsWith(i.key + '/'))?.label}
          </Typography.Text>
          {menuUsuario}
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
      <Layout.Header style={{ display: 'flex', alignItems: 'center', gap: 24, background: COLOR_BARRA }}>
        {/* El nombre lleva al Inicio, donde están todos los módulos en tarjetas. */}
        <Tooltip title="Ir al inicio">
          {/* El logo entero a esta altura deja el texto ilegible: el ícono y el nombre aparte. */}
          <Flex align="center" gap={8} style={{ cursor: 'pointer' }} onClick={() => navigate('/inicio')}>
            <img src={LOGO_ICONO_BLANCO} alt="" style={{ height: 46, display: 'block' }} />
            <Typography.Title level={3} style={{ color: 'white', margin: 0, whiteSpace: 'nowrap', fontFamily: 'Georgia, serif' }}>
              {NOMBRE}
            </Typography.Title>
          </Flex>
        </Tooltip>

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

        {menuUsuario}
      </Layout.Header>

      <Layout.Content style={{ padding: 24 }}>{children}</Layout.Content>
    </Layout>
  );
}
