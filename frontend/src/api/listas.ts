import { apiClient } from './client';
import type { ItemLista, ListaProveedor, ResultadoImportacion, VistaPreviaLista } from '../types';

function formulario(proveedorId: number, archivo: File): FormData {
  const form = new FormData();
  form.append('proveedorId', String(proveedorId));
  form.append('archivo', archivo);
  return form;
}

export async function previsualizarLista(proveedorId: number, archivo: File): Promise<VistaPreviaLista> {
  return (await apiClient.post<VistaPreviaLista>('/api/listas/previsualizar', formulario(proveedorId, archivo))).data;
}

export async function confirmarLista(proveedorId: number, archivo: File): Promise<ResultadoImportacion> {
  return (await apiClient.post<ResultadoImportacion>('/api/listas', formulario(proveedorId, archivo))).data;
}

export async function listarListas(): Promise<ListaProveedor[]> {
  return (await apiClient.get<ListaProveedor[]>('/api/listas')).data;
}

export async function itemsDeLista(id: number): Promise<ItemLista[]> {
  return (await apiClient.get<ItemLista[]>(`/api/listas/${id}/items`)).data;
}

export async function retirarLista(id: number): Promise<ListaProveedor> {
  return (await apiClient.post<ListaProveedor>(`/api/listas/${id}/retirar`)).data;
}

/** Con cliente: los precios con sus márgenes especiales por proveedor. */
export async function catalogoDeLaSemana(clienteId?: number): Promise<ItemLista[]> {
  return (await apiClient.get<ItemLista[]>('/api/semana', { params: { clienteId } })).data;
}

export interface FormatoItem {
  itemId: number;
  unidadesPorBulto: number;
  precioPorBulto: boolean;
}

/** Listas en PDF: confirma unidades por bulto y si el precio es por caja. */
export async function confirmarFormato(listaId: number, items: FormatoItem[]): Promise<ItemLista[]> {
  return (await apiClient.put<ItemLista[]>(`/api/listas/${listaId}/formato`, { items })).data;
}
