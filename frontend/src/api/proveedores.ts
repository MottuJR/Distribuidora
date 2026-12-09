import { apiClient } from './client';
import type { Proveedor } from '../types';

export type ProveedorPayload = Omit<Proveedor, 'id' | 'margenPorcentaje'>;

export async function listarProveedores(): Promise<Proveedor[]> {
  return (await apiClient.get<Proveedor[]>('/api/proveedores')).data;
}

export async function crearProveedor(payload: ProveedorPayload): Promise<Proveedor> {
  return (await apiClient.post<Proveedor>('/api/proveedores', payload)).data;
}

/** Margen propio del proveedor; null = vuelve al general. */
export async function cambiarMargenProveedor(id: number, margenPorcentaje: number | null): Promise<Proveedor> {
  return (await apiClient.put<Proveedor>(`/api/proveedores/${id}/margen`, { margenPorcentaje })).data;
}

export async function actualizarProveedor(id: number, payload: ProveedorPayload): Promise<Proveedor> {
  return (await apiClient.put<Proveedor>(`/api/proveedores/${id}`, payload)).data;
}
