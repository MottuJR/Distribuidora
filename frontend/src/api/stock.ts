import { apiClient } from './client';
import type { ItemStock, MovimientoStock, TipoAjusteStock } from '../types';

export async function listarStock(): Promise<ItemStock[]> {
  return (await apiClient.get<ItemStock[]>('/api/stock')).data;
}

/** Lo que se puede vender del depósito al tomar un pedido. */
export async function stockDisponible(clienteId?: number): Promise<ItemStock[]> {
  return (await apiClient.get<ItemStock[]>('/api/stock/disponible', { params: { clienteId } })).data;
}

export async function movimientosDeStock(productoId: number): Promise<MovimientoStock[]> {
  return (await apiClient.get<MovimientoStock[]>(`/api/stock/${productoId}/movimientos`)).data;
}

export async function ajustarStock(productoId: number, cantidad: number, tipo: TipoAjusteStock, motivo: string): Promise<ItemStock> {
  return (await apiClient.post<ItemStock>(`/api/stock/${productoId}/ajuste`, { cantidad, tipo, motivo })).data;
}
