import { apiClient } from './client';
import type { Cliente } from '../types';

export type ClientePayload = Omit<Cliente, 'id'>;

export async function listarClientes(): Promise<Cliente[]> {
  return (await apiClient.get<Cliente[]>('/api/clientes')).data;
}

export async function obtenerCliente(id: number): Promise<Cliente> {
  return (await apiClient.get<Cliente>(`/api/clientes/${id}`)).data;
}

export async function crearCliente(payload: ClientePayload): Promise<Cliente> {
  return (await apiClient.post<Cliente>('/api/clientes', payload)).data;
}

export async function actualizarCliente(id: number, payload: ClientePayload): Promise<Cliente> {
  return (await apiClient.put<Cliente>(`/api/clientes/${id}`, payload)).data;
}

/**
 * Margen especial de un cliente para todo lo de un proveedor o para una categoría (uno de los dos). Pisa el del
 * producto, la categoría y el general; si un producto cae en los dos, gana el de la categoría.
 */
export interface MargenCliente {
  proveedorId: number | null;
  proveedorNombre?: string | null;
  categoriaId: number | null;
  categoriaNombre?: string | null;
  margenPorcentaje: number;
}

export async function margenesDeCliente(id: number): Promise<MargenCliente[]> {
  return (await apiClient.get<MargenCliente[]>(`/api/clientes/${id}/margenes`)).data;
}

export async function guardarMargenesDeCliente(id: number, margenes: MargenCliente[]): Promise<MargenCliente[]> {
  return (await apiClient.put<MargenCliente[]>(`/api/clientes/${id}/margenes`, margenes)).data;
}
