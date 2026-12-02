import { apiClient } from './client';

export type MedioGasto = 'EFECTIVO' | 'TRANSFERENCIA' | 'OTRO';

export const MEDIOS_GASTO: Record<MedioGasto, string> = {
  EFECTIVO: 'Efectivo',
  TRANSFERENCIA: 'Transferencia',
  OTRO: 'Otro',
};

export interface Gasto {
  id: number;
  fecha: string;
  categoriaId: number;
  categoriaNombre: string;
  descripcion: string;
  monto: number;
  medio: MedioGasto;
  cuentaId: number | null;
  cuentaNombre: string | null;
  usuarioNombre: string;
  anulado: boolean;
  motivoAnulacion: string | null;
}

export interface CategoriaGasto {
  id: number;
  nombre: string;
  activa: boolean;
}

export interface GastoPayload {
  fecha: string;
  categoriaId: number;
  descripcion: string;
  monto: number;
  medio: MedioGasto;
  cuentaId: number | null;
}

export async function buscarGastos(desde: string, hasta: string, categoriaId?: number): Promise<Gasto[]> {
  return (await apiClient.get<Gasto[]>('/api/gastos', { params: { desde, hasta, categoriaId } })).data;
}

export async function crearGasto(payload: GastoPayload): Promise<Gasto> {
  return (await apiClient.post<Gasto>('/api/gastos', payload)).data;
}

export async function actualizarGasto(id: number, payload: GastoPayload): Promise<Gasto> {
  return (await apiClient.put<Gasto>(`/api/gastos/${id}`, payload)).data;
}

export async function anularGasto(id: number, motivo: string): Promise<Gasto> {
  return (await apiClient.post<Gasto>(`/api/gastos/${id}/anular`, { motivo })).data;
}

export async function listarCategoriasGasto(): Promise<CategoriaGasto[]> {
  return (await apiClient.get<CategoriaGasto[]>('/api/categorias-gasto')).data;
}

export async function crearCategoriaGasto(nombre: string): Promise<CategoriaGasto> {
  return (await apiClient.post<CategoriaGasto>('/api/categorias-gasto', { nombre })).data;
}
