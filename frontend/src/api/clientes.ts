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
