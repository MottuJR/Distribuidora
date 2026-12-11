import { apiClient } from './client';
import type { Compra, DestinoExtra, ListaSemana, NotaCreditoProveedor } from '../types';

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

export async function actualizarBultos(id: number, items: { itemListaId: number; bultos: number; unidades?: number }[]): Promise<Compra> {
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

// ---------------------------------------------------------------- Recepción de la mercadería

export async function cargarRemito(id: number, archivo: File): Promise<Compra> {
  const form = new FormData();
  form.append('archivo', archivo);
  return (await apiClient.post<Compra>(`/api/compras/${id}/recepcion/remito`, form)).data;
}

/** Sin remito en PDF: se da por hecho que llegó todo lo comprado y se corrige a mano. */
/** Vuelve atrás la recepción empezada, para elegir de nuevo remito o a mano. */
export async function deshacerRecepcion(id: number): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/recepcion/deshacer`)).data;
}

export async function recibirAMano(id: number): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/recepcion/a-mano`)).data;
}

export interface CambioRecepcion {
  itemListaId: number;
  unidadesRecibidas: number;
  costoUnitario?: number | null;
  destinoExtra?: DestinoExtra | null;
}

export async function actualizarRecepcion(id: number, items: CambioRecepcion[]): Promise<Compra> {
  return (await apiClient.put<Compra>(`/api/compras/${id}/recepcion`, { items })).data;
}

/** Llegó algo que no está en la recepción (no vino en el remito o no se leyó). Se suma a lo que ya figure. */
export async function agregarRecibido(id: number, datos: { productoId: number; bultos: number; unidades: number; costoUnitario: number | null }): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/recepcion/productos`, datos)).data;
}

export async function sacarFaltante(id: number, pedidoId: number, itemListaId: number, unidades: number): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/recepcion/faltantes`, { pedidoId, itemListaId, unidades })).data;
}

export async function devolverFaltante(id: number, faltanteId: number): Promise<Compra> {
  return (await apiClient.delete<Compra>(`/api/compras/${id}/recepcion/faltantes/${faltanteId}`)).data;
}

/** Recibe un renglón del remito que no está en la lista: con un producto del proveedor o (null) creándolo con los datos del remito. */
export async function recibirSinProducto(id: number, renglonId: number, productoId: number | null): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/recepcion/sin-producto/${renglonId}`, { productoId })).data;
}

/** Unidades que el proveedor cobró en el remito y no mandó (0 = ninguna): arma la nota de crédito de la compra. */
export async function marcarCobradoSinMandar(id: number, itemListaId: number, unidades: number): Promise<Compra> {
  return (await apiClient.put<Compra>(`/api/compras/${id}/recepcion/cobrado-sin-mandar/${itemListaId}`, null,
    { params: { unidades } })).data;
}

export async function aplicarNotaCredito(id: number, notaId: number): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/notas-credito/${notaId}`)).data;
}

export async function desaplicarNotaCredito(id: number, notaId: number): Promise<Compra> {
  return (await apiClient.delete<Compra>(`/api/compras/${id}/notas-credito/${notaId}`)).data;
}

/** Notas de crédito de proveedores que todavía no se aplicaron (lo que nos deben). */
export async function notasCreditoPendientes(): Promise<NotaCreditoProveedor[]> {
  return (await apiClient.get<NotaCreditoProveedor[]>('/api/compras/notas-credito/pendientes')).data;
}

/** Reabre la recepción cerrada para corregirla: sale del depósito lo que entró con la compra. */
export async function reabrirRecepcion(id: number): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/recepcion/reabrir`)).data;
}

export async function cerrarRecepcion(id: number): Promise<Compra> {
  return (await apiClient.post<Compra>(`/api/compras/${id}/recepcion/cerrar`)).data;
}

/** Abre el PDF del remito en otra pestaña. */
export async function verRemito(id: number): Promise<void> {
  const ventana = window.open('', '_blank'); // antes del await, para que el navegador no la bloquee
  const respuesta = await apiClient.get<Blob>(`/api/compras/${id}/remito`, { responseType: 'blob' });
  const url = URL.createObjectURL(new Blob([respuesta.data], { type: 'application/pdf' }));
  if (ventana) ventana.location.href = url;
  else window.location.href = url;
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}

// ---------------------------------------------------------------- Compra para el depósito

/** Compra de productos cargados a mano (no de la lista de la semana): todo lo que llega va al depósito. */
export async function nuevaCompraDeposito(proveedorId: number): Promise<Compra> {
  return (await apiClient.post<Compra>('/api/compras/deposito', { proveedorId })).data;
}

/** Agrega el producto o le cambia bultos, unidades y costo por unidad (null = el del producto). */
export async function guardarProductoDeposito(id: number, item: { productoId: number; bultos: number; unidades?: number; costoUnitario?: number | null }): Promise<Compra> {
  return (await apiClient.put<Compra>(`/api/compras/${id}/deposito/productos`, item)).data;
}

export async function quitarProductoDeposito(id: number, itemListaId: number): Promise<Compra> {
  return (await apiClient.delete<Compra>(`/api/compras/${id}/deposito/productos/${itemListaId}`)).data;
}
