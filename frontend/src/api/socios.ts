import { apiClient } from './client';
import type { CuentaSocio, Socio, TipoMedio, TipoMovimientoSocio } from '../types';

export interface SocioPayload {
  nombre: string;
  telefono?: string | null;
  notas?: string | null;
  esDueno: boolean;
  activo?: boolean;
}

export interface MovimientoSocioPayload {
  fecha: string;
  tipo: TipoMovimientoSocio;
  medio: TipoMedio;
  monto: number;
  detalle?: string | null;
}

export async function listarSocios(): Promise<Socio[]> {
  return (await apiClient.get<Socio[]>('/api/socios')).data;
}

export async function crearSocio(payload: SocioPayload): Promise<Socio> {
  return (await apiClient.post<Socio>('/api/socios', payload)).data;
}

export async function actualizarSocio(id: number, payload: SocioPayload): Promise<Socio> {
  return (await apiClient.put<Socio>(`/api/socios/${id}`, payload)).data;
}

export async function cuentaSocio(id: number): Promise<CuentaSocio> {
  return (await apiClient.get<CuentaSocio>(`/api/socios/${id}/cuenta`)).data;
}

export async function registrarMovimientoSocio(id: number, payload: MovimientoSocioPayload): Promise<CuentaSocio> {
  return (await apiClient.post<CuentaSocio>(`/api/socios/${id}/movimientos`, payload)).data;
}

export async function anularMovimientoSocio(movimientoId: number, motivo: string): Promise<CuentaSocio> {
  return (await apiClient.post<CuentaSocio>(`/api/socios/movimientos/${movimientoId}/anular`, { motivo })).data;
}
