import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { ConfigProvider } from 'antd';
import esES from 'antd/locale/es_ES';
import './index.css';
import App from './App.tsx';

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ConfigProvider
      locale={esES}
      theme={{
        token: { colorPrimary: '#1677ff' },
        // El header y el menú usan el azul primario (ver AppLayout): el ítem activo se resalta con
        // un navy oscuro para que no se pierda contra el fondo. Para cambiar el color de marca,
        // tocar acá, en AppLayout y en LoginPage.
        components: {
          Menu: {
            darkItemBg: 'transparent',
            darkItemSelectedBg: '#001529',
            darkItemHoverBg: 'rgba(0, 0, 0, 0.2)',
          },
        },
      }}
    >
      <App />
    </ConfigProvider>
  </StrictMode>,
);
