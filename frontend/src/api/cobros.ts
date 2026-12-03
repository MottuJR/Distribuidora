import { apiClient } from './client';
import type { Cobro, CuentaCorriente, CuentaDestino, SaldoCliente, TipoMedio } from '../types';

export type CuentaDestinoPayload = Omit<CuentaDestino, 'id'>;

export async function listarCuentas(): Promise<CuentaDestino[]> {
  return (await apiClient.get<CuentaDestino[]>('/api/cuentas-destino')).data;
}

export async function crearCuenta(payload: CuentaDestinoPayload): Promise<CuentaDestino> {
  return (await apiClient.post<CuentaDestino>('/api/cuentas-destino', payload)).data;
}

export async function actualizarCuenta(id: number, payload: CuentaDestinoPayload): Promise<CuentaDestino> {
  return (await apiClient.put<CuentaDestino>(`/api/cuentas-destino/${id}`, payload)).data;
}

export interface CobroPayload {
  clienteId: number;
  pedidoId: number | null;
  observaciones: string | null;
  medios: { tipo: TipoMedio; monto: number; cuentaDestinoId: number | null }[];
}

export async function buscarCobros(filtro: { clienteId?: number; desde?: string; hasta?: string }): Promise<Cobro[]> {
  return (await apiClient.get<Cobro[]>('/api/cobros', { params: filtro })).data;
}

export async function registrarCobro(payload: CobroPayload): Promise<Cobro> {
  return (await apiClient.post<Cobro>('/api/cobros', payload)).data;
}

/** Anula una sola parte del cobro (el efectivo o una transferencia); el resto sigue vigente. */
export async function anularMedioCobro(id: number, medioId: number, motivo: string): Promise<Cobro> {
  return (await apiClient.post<Cobro>(`/api/cobros/${id}/medios/${medioId}/anular`, { motivo })).data;
}

export async function anularCobro(id: number, motivo: string): Promise<Cobro> {
  return (await apiClient.post<Cobro>(`/api/cobros/${id}/anular`, { motivo })).data;
}

export async function adjuntarComprobante(cobroId: number, medioId: number, archivo: File): Promise<Cobro> {
  const form = new FormData();
  form.append('archivo', archivo);
  return (await apiClient.post<Cobro>(`/api/cobros/${cobroId}/medios/${medioId}/comprobante`, form)).data;
}

/** Abre el comprobante en otra pestaña (se baja con el token, por eso no es un link directo). */
export async function abrirComprobante(id: number): Promise<void> {
  const ventana = window.open('', '_blank');
  const { data } = await apiClient.get<Blob>(`/api/comprobantes/${id}`, { responseType: 'blob' });
  const url = URL.createObjectURL(data);
  if (ventana) {
    ventana.location.href = url;
  } else {
    window.location.href = url;
  }
}

export async function saldosClientes(): Promise<SaldoCliente[]> {
  return (await apiClient.get<SaldoCliente[]>('/api/cuenta-corriente')).data;
}

export async function cuentaCorriente(clienteId: number): Promise<CuentaCorriente> {
  return (await apiClient.get<CuentaCorriente>(`/api/cuenta-corriente/${clienteId}`)).data;
}
