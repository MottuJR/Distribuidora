import { apiClient } from './client';
import type { BultoConsolidado, EstadoPedido, Pedido } from '../types';

export interface PedidoPayload {
  clienteId: number;
  observaciones: string | null;
  /** Solo el dueño, al editar: las líneas toman el precio de hoy. */
  recalcularPrecios?: boolean;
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

/** Se rompió en el reparto: se le sacan esas unidades a la línea (clave "L…" o "S…") y quedan como pérdida. */
export async function registrarRotura(id: number, clave: string, unidades: number, motivo: string): Promise<Pedido> {
  return (await apiClient.post<Pedido>(`/api/pedidos/${id}/roturas`, { clave, unidades, motivo })).data;
}

/** Fue un error: las unidades vuelven al pedido (solo el dueño, con el pedido pendiente). */
export async function deshacerRotura(roturaId: number): Promise<Pedido> {
  return (await apiClient.post<Pedido>(`/api/pedidos/roturas/${roturaId}/deshacer`)).data;
}

export async function bultosDeLaSemana(): Promise<BultoConsolidado[]> {
  return (await apiClient.get<BultoConsolidado[]>('/api/pedidos/bultos')).data;
}

/**
 * Solo el dueño: qué precio tendría hoy cada línea del pedido pendiente (márgenes actuales, incluido el especial
 * del cliente). No guarda nada: se aplica al guardar el pedido con recalcularPrecios.
 */
export async function preciosActuales(id: number): Promise<{ clave: string; precioUnitario: number }[]> {
  return (await apiClient.get<{ clave: string; precioUnitario: number }[]>(`/api/pedidos/${id}/precios-actuales`)).data;
}
