import { apiClient } from './client';
import type { EstadoRevision, HistorialCosto, Producto } from '../types';

export interface FiltroProductos {
  proveedorId?: number;
  categoriaId?: number;
  sinCategoria?: boolean;
  estado?: EstadoRevision;
  rubro?: string;
}

export interface ActualizarProductoPayload {
  nombre: string;
  presentacion: string | null;
  unidadesPorBulto: number;
  categoriaId: number | null;
  margenPorcentaje: number | null;
  revisado: boolean;
  /** Solo productos de listas en PDF: el precio de la lista es por caja; si cambia se corrigen la lista y los pedidos pendientes. */
  precioPorBulto?: boolean | null;
  /** Costo por unidad: cambia también el de la lista de esta semana y el del depósito; el precio se recalcula con el margen. */
  costoUnitario?: number | null;
}

export async function buscarProductos(filtro: FiltroProductos): Promise<Producto[]> {
  return (await apiClient.get<Producto[]>('/api/productos', { params: filtro })).data;
}

export async function cantidadARevisar(): Promise<number> {
  return (await apiClient.get<{ cantidad: number }>('/api/productos/a-revisar/cantidad')).data.cantidad;
}

export async function actualizarProducto(id: number, payload: ActualizarProductoPayload): Promise<Producto> {
  return (await apiClient.put<Producto>(`/api/productos/${id}`, payload)).data;
}

export async function aceptarNombreProveedor(id: number): Promise<Producto> {
  return (await apiClient.post<Producto>(`/api/productos/${id}/aceptar-nombre-proveedor`)).data;
}

export async function revisarLote(productoIds: number[], categoriaId: number | null): Promise<number> {
  return (await apiClient.post<{ actualizados: number }>('/api/productos/revisar-lote', { productoIds, categoriaId }))
    .data.actualizados;
}

export async function historialCostos(productoId: number): Promise<HistorialCosto[]> {
  return (await apiClient.get<HistorialCosto[]>(`/api/productos/${productoId}/historial-costos`)).data;
}

export interface CrearProductoPayload {
  proveedorId: number;
  codigoBarras?: string | null;
  nombre: string;
  presentacion?: string | null;
  unidadesPorBulto: number;
  costoUnitario: number;
  categoriaId?: number | null;
  margenPorcentaje?: number | null;
}

/** Alta a mano (sin código de barras, el sistema le pone uno interno MAN-…). */
export async function crearProducto(payload: CrearProductoPayload): Promise<Producto> {
  return (await apiClient.post<Producto>('/api/productos', payload)).data;
}
