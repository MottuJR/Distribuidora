import { apiClient } from './client';
import type { Compra, ListaSemana } from '../types';

export async function semanaCompras(): Promise<ListaSemana[]> {
  return (await apiClient.get<ListaSemana[]>('/api/compras/semana')).data;
}

export async function historialCompras(): Promise<Compra[]> {
  return (await apiClient.get<Compra[]>('/api/compras')).data;
}

export async function cerrarPedidos(listaId: number): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/cerrar/${listaId}`)).data;
}

export async function obtenerCompra(id: number): Promise<Compra> {
  return (await apiClient.get<Compra>(`/api/compras/${id}`)).data;
}

export async function actualizarBultos(id: number, items: { itemListaId: number; bultos: number }[]): Promise<Compra> {
  return (await apiClient.put<Compra>(`/api/compras/${id}/bultos`, { items })).data;
}

export async function confirmarCompra(id: number): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/confirmar`)).data;
}

export async function reabrirPedidos(compraId: number): Promise<void> {
  await apiClient.delete(`/api/compras/${compraId}`);
}

/** Baja el Excel del pedido al proveedor (con la columna PEDIDO completa). */
export async function descargarExcelCompra(id: number): Promise<void> {
  const respuesta = await apiClient.get<Blob>(`/api/compras/${id}/excel`, { responseType: 'blob' });
  const disposicion = String(respuesta.headers['content-disposition'] ?? '');
  const nombre = /filename\*=UTF-8''([^;]+)/.exec(disposicion)?.[1];
  const a = document.createElement('a');
  a.href = URL.createObjectURL(respuesta.data);
  a.download = nombre ? decodeURIComponent(nombre) : `pedido-${id}.xlsx`;
  a.click();
  URL.revokeObjectURL(a.href);
}
