import { apiClient } from './client';
import type { Gasto } from './gastos';
import type { Rol } from '../types';

export type EstadoConsumo = 'PENDIENTE' | 'DESCONTADO' | 'BONIFICADO' | 'ANULADO';

export const ESTADOS_CONSUMO: Record<EstadoConsumo, { texto: string; color: string }> = {
  PENDIENTE: { texto: 'Lo debe', color: 'orange' },
  DESCONTADO: { texto: 'Descontado', color: 'blue' },
  BONIFICADO: { texto: 'Bonificado', color: 'green' },
  ANULADO: { texto: 'Anulado', color: 'default' },
};

export interface Empleado {
  id: number;
  nombre: string;
  rol: Rol;
  activo: boolean;
  /** % sobre el costo de lo que saca (0 = al costo). */
  margenConsumo: number;
  consumosPendientes: number;
  totalPendiente: number;
}

export interface Consumo {
  id: number;
  fecha: string;
  empleadoId: number;
  productoId: number;
  productoNombre: string;
  cantidad: number;
  costoUnitario: number;
  margen: number;
  total: number;
  estado: EstadoConsumo;
  gastoId: number | null;
  resueltoEl: string | null;
  motivo: string | null;
  registradoPor: string;
  resueltoPor: string | null;
}

export interface CuentaEmpleado {
  empleado: Empleado;
  pagos: Gasto[];
  consumos: Consumo[];
  pagadoEsteMes: number;
  adelantosEsteMes: number;
  consumidoEsteMes: number;
}

export async function listarEmpleados(): Promise<Empleado[]> {
  return (await apiClient.get<Empleado[]>('/api/empleados')).data;
}

export async function cuentaDeEmpleado(id: number): Promise<CuentaEmpleado> {
  return (await apiClient.get<CuentaEmpleado>(`/api/empleados/${id}/cuenta`)).data;
}

export async function miCuenta(): Promise<CuentaEmpleado> {
  return (await apiClient.get<CuentaEmpleado>('/api/mi-cuenta')).data;
}

/** Un producto del depósito con lo que le sale al empleado que lo saca (costo + su margen). */
export interface ProductoParaSacar {
  productoId: number;
  codigoBarras: string;
  nombre: string;
  presentacion: string | null;
  cantidad: number;
  precioUnitario: number;
}

export async function paraSacarDelDeposito(): Promise<ProductoParaSacar[]> {
  return (await apiClient.get<ProductoParaSacar[]>('/api/mi-cuenta/deposito')).data;
}

/** El empleado se anota a sí mismo lo que sacó del depósito (hoy). */
export async function anotarLoQueSaque(productoId: number, cantidad: number): Promise<Consumo> {
  return (await apiClient.post<Consumo>('/api/mi-cuenta/consumos', { productoId, cantidad })).data;
}

export async function actualizarMargenEmpleado(id: number, margen: number): Promise<Empleado> {
  return (await apiClient.put<Empleado>(`/api/empleados/${id}/margen`, { margen })).data;
}

export async function registrarConsumo(empleadoId: number, productoId: number, cantidad: number, fecha?: string): Promise<Consumo> {
  return (await apiClient.post<Consumo>(`/api/empleados/${empleadoId}/consumos`, { productoId, cantidad, fecha })).data;
}

export async function anularConsumo(id: number, motivo: string): Promise<Consumo> {
  return (await apiClient.post<Consumo>(`/api/consumos/${id}/anular`, { motivo })).data;
}

export async function bonificarConsumo(id: number, motivo?: string): Promise<Consumo> {
  return (await apiClient.post<Consumo>(`/api/consumos/${id}/bonificar`, { motivo })).data;
}
