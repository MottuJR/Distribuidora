import { apiClient } from './client';

export interface Configuracion {
  margenGeneral: number;
}

export async function obtenerConfiguracion(): Promise<Configuracion> {
  return (await apiClient.get<Configuracion>('/api/configuracion')).data;
}

export async function actualizarConfiguracion(configuracion: Configuracion): Promise<Configuracion> {
  return (await apiClient.put<Configuracion>('/api/configuracion', configuracion)).data;
}
