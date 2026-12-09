import { apiClient } from './client';
import type { DestinoDevolucion, LineaAcreditable, MotivoNotaCredito, NotaCredito } from '../types';

export interface NotaCreditoPayload {
  clienteId: number;
  pedidoId: number | null;
  motivo: MotivoNotaCredito;
  detalle: string | null;
  montoLibre: number;
  items: { clave: string; unidades: number; destino: DestinoDevolucion }[];
}

export const MOTIVOS_NOTA: { value: MotivoNotaCredito; label: string }[] = [
  { value: 'DEVOLUCION', label: 'Devolución' },
  { value: 'MERCADERIA_DANADA', label: 'Mercadería dañada o vencida' },
  { value: 'DESCUENTO', label: 'Descuento o bonificación' },
  { value: 'ERROR_PRECIO', label: 'Error de precio' },
  { value: 'OTRO', label: 'Otro' },
];

export async function obtenerNotaCredito(id: number): Promise<NotaCredito> {
  return (await apiClient.get<NotaCredito>(`/api/notas-credito/${id}`)).data;
}

export async function acreditableDePedido(pedidoId: number): Promise<LineaAcreditable[]> {
  return (await apiClient.get<LineaAcreditable[]>(`/api/notas-credito/pedido/${pedidoId}`)).data;
}

export async function crearNotaCredito(payload: NotaCreditoPayload): Promise<NotaCredito> {
  return (await apiClient.post<NotaCredito>('/api/notas-credito', payload)).data;
}

export async function anularNotaCredito(id: number, motivo: string): Promise<NotaCredito> {
  return (await apiClient.post<NotaCredito>(`/api/notas-credito/${id}/anular`, { motivo })).data;
}
