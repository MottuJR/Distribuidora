import { apiClient } from './client';
import type { BultoConsolidado, EstadoPedido, Pedido } from '../types';

export interface PedidoPayload {
  clienteId: number;
  observaciones: string | null;
  /** Cada línea es de la lista de la semana (itemListaId) o del depósito (productoStockId). */
  items: { itemListaId: number | null; productoStockId: number | null; bultos: number; unidades: number }[];
}

export interface FiltroPedidos {
  clienteId?: number;
  vendedorId?: number;
  estado?: EstadoPedido;
  desde?: string;
  hasta?: string;
}

export async function buscarPedidos(filtro: FiltroPedidos): Promise<Pedido[]> {
  return (await apiClient.get<Pedido[]>('/api/pedidos', { params: filtro })).data;
}

export async function obtenerPedido(id: number): Promise<Pedido> {
  return (await apiClient.get<Pedido>(`/api/pedidos/${id}`)).data;
}

export async function crearPedido(payload: PedidoPayload): Promise<Pedido> {
  return (await apiClient.post<Pedido>('/api/pedidos', payload)).data;
}

export async function actualizarPedido(id: number, payload: PedidoPayload): Promise<Pedido> {
  return (await apiClient.put<Pedido>(`/api/pedidos/${id}`, payload)).data;
}

export async function entregarPedido(id: number): Promise<Pedido> {
  return (await apiClient.post<Pedido>(`/api/pedidos/${id}/entregar`)).data;
}

export async function cancelarPedido(id: number): Promise<Pedido> {
  return (await apiClient.post<Pedido>(`/api/pedidos/${id}/cancelar`)).data;
}

export async function bultosDeLaSemana(): Promise<BultoConsolidado[]> {
  return (await apiClient.get<BultoConsolidado[]>('/api/pedidos/bultos')).data;
}
