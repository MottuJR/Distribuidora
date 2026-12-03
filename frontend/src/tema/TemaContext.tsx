import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { ConfigProvider, theme, type ThemeConfig } from 'antd';
import esES from 'antd/locale/es_ES';

/** 'sistema' sigue al celular o la computadora; 'claro' y 'oscuro' los elige el usuario. */
export type ModoTema = 'sistema' | 'claro' | 'oscuro';

const CLAVE = 'erp_tema';
const consulta = () => window.matchMedia('(prefers-color-scheme: dark)');

interface Tema {
  modo: ModoTema;
  oscuro: boolean;
  setModo: (m: ModoTema) => void;
}

const TemaContext = createContext<Tema>({ modo: 'sistema', oscuro: false, setModo: () => undefined });

export const useTema = () => useContext(TemaContext);

/**
 * Modo claro u oscuro de toda la app (se guarda en este dispositivo). Antd se pasa solo con su
 * algoritmo oscuro; lo que tiene colores propios usa los tokens del tema (theme.useToken) o las
 * variables CSS de antd (--ant-...). El remito se imprime, así que queda siempre blanco.
 */
export function TemaProvider({ children }: { children: ReactNode }) {
  const [modo, setModoState] = useState<ModoTema>(() => (localStorage.getItem(CLAVE) as ModoTema) ?? 'sistema');
  const [sistemaOscuro, setSistemaOscuro] = useState(() => consulta().matches);

  useEffect(() => {
    const mq = consulta();
    const cambio = (e: MediaQueryListEvent) => setSistemaOscuro(e.matches);
    mq.addEventListener('change', cambio);
    return () => mq.removeEventListener('change', cambio);
  }, []);

  const oscuro = modo === 'oscuro' || (modo === 'sistema' && sistemaOscuro);

  const configTema: ThemeConfig = {
    algorithm: oscuro ? theme.darkAlgorithm : theme.defaultAlgorithm,
    token: { colorPrimary: '#1677ff' },
    // La barra es oscura (COLOR_BARRA en marca.ts) con el logo en blanco, en los dos modos: el
    // ítem activo del menú es una pestaña del color de la página (index.css).
    components: {
      Menu: {
        darkItemBg: 'transparent',
        darkItemSelectedBg: 'transparent',
        darkItemHoverBg: 'transparent',
      },
    },
  };

  useEffect(() => {
    // Los avisos (message.success, etc.) se llaman sin contexto: así también siguen el tema.
    ConfigProvider.config({
      holderRender: (hijos) => <ConfigProvider locale={esES} theme={configTema}>{hijos}</ConfigProvider>,
    });
    // Fondo de las páginas sin Layout (remito) y controles nativos (scroll, inputs de fecha).
    document.documentElement.style.colorScheme = oscuro ? 'dark' : 'light';
    document.documentElement.dataset.tema = oscuro ? 'oscuro' : 'claro';
    document.body.style.background = oscuro ? '#000' : '#f5f5f5';
  }, [oscuro]);

  function setModo(m: ModoTema) {
    localStorage.setItem(CLAVE, m);
    setModoState(m);
  }

  return (
    <TemaContext.Provider value={{ modo, oscuro, setModo }}>
      <ConfigProvider locale={esES} theme={configTema}>{children}</ConfigProvider>
    </TemaContext.Provider>
  );
}
