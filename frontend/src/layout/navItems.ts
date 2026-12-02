import type { Rol } from '../types';

export interface NavItem {
  key: string;
  label: string;
  roles: Rol[];
}

// Única fuente de verdad para qué roles pueden ver cada sección: la usan tanto el menú
// (para no mostrar links a los que no tienen acceso) como las rutas (para bloquear el acceso
// directo por URL) — así no hay forma de que queden desincronizados.
export const NAV_ITEMS: NavItem[] = [
  { key: '/inicio', label: 'Inicio', roles: ['DUENO', 'DEPOSITO', 'VENDEDOR', 'CLIENTE'] },
  { key: '/semana', label: 'Lista de la semana', roles: ['DUENO', 'DEPOSITO', 'VENDEDOR'] },
  { key: '/pedidos', label: 'Pedidos', roles: ['DUENO', 'DEPOSITO', 'VENDEDOR'] },
  { key: '/clientes', label: 'Clientes', roles: ['DUENO', 'DEPOSITO', 'VENDEDOR'] },
  { key: '/cobros', label: 'Cobros', roles: ['DUENO', 'VENDEDOR'] },
  { key: '/compras', label: 'Compras', roles: ['DUENO', 'DEPOSITO'] },
  { key: '/stock', label: 'Stock', roles: ['DUENO', 'DEPOSITO'] },
  { key: '/listas', label: 'Listas de proveedores', roles: ['DUENO', 'DEPOSITO'] },
  { key: '/productos', label: 'Productos', roles: ['DUENO', 'DEPOSITO'] },
  { key: '/categorias', label: 'Categorías', roles: ['DUENO', 'DEPOSITO'] },
  { key: '/proveedores', label: 'Proveedores', roles: ['DUENO', 'DEPOSITO'] },
  { key: '/gastos', label: 'Gastos', roles: ['DUENO'] },
  { key: '/empleados', label: 'Empleados', roles: ['DUENO'] },
  { key: '/reportes', label: 'Reportes', roles: ['DUENO'] },
  { key: '/cuentas', label: 'Cuentas', roles: ['DUENO'] },
  { key: '/configuracion', label: 'Configuración', roles: ['DUENO'] },
  { key: '/auditoria', label: 'Auditoría', roles: ['DUENO'] },
  { key: '/usuarios', label: 'Usuarios', roles: ['DUENO'] },
  { key: '/mi-cuenta', label: 'Mi cuenta', roles: ['DEPOSITO', 'VENDEDOR'] },
];

// Destino de redirect cuando el usuario entra a una ruta que no le corresponde (o hace login):
// la primera sección de NAV_ITEMS que su rol puede ver.
export function primeraRutaPermitida(hasRole: (...roles: Rol[]) => boolean): string {
  return NAV_ITEMS.find((item) => hasRole(...item.roles))?.key ?? '/login';
}
