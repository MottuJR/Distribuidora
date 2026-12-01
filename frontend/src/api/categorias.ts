import { apiClient } from './client';
import type { Categoria } from '../types';

export type CategoriaPayload = Omit<Categoria, 'id'>;

export async function listarCategorias(): Promise<Categoria[]> {
  return (await apiClient.get<Categoria[]>('/api/categorias')).data;
}

export async function crearCategoria(payload: CategoriaPayload): Promise<Categoria> {
  return (await apiClient.post<Categoria>('/api/categorias', payload)).data;
}

export async function actualizarCategoria(id: number, payload: CategoriaPayload): Promise<Categoria> {
  return (await apiClient.put<Categoria>(`/api/categorias/${id}`, payload)).data;
}
