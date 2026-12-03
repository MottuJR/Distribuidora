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
        // La barra es oscura (COLOR_BARRA en marca.ts) con el logo en blanco: el ítem activo del
        // menú es una pestaña del color de la página (index.css). Para cambiar colores, tocar acá, en marca.ts y en LoginPage.
        components: {
          Menu: {
            darkItemBg: 'transparent',
            darkItemSelectedBg: 'transparent', // el degradé del activo está en index.css
            darkItemHoverBg: 'transparent',
          },
        },
      }}
    >
      <App />
    </ConfigProvider>
  </StrictMode>,
);
