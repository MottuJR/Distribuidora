import { Grid } from 'antd';

/** true en pantallas chicas (celular, menos de 768 px): ahí se usan listas en vez de tablas. */
export function useEsCelular(): boolean {
  const screens = Grid.useBreakpoint();
  // Antes de medir, useBreakpoint devuelve {}: se asume escritorio.
  return screens.md === false;
}
