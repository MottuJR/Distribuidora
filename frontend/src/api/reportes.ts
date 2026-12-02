import { apiClient } from './client';

export type Agrupacion = 'DIA' | 'SEMANA' | 'MES';

export interface Totales {
  vendido: number;
  costo: number;
  ganancia: number;
  pedidos: number;
  clientes: number;
  unidades: number;
  cobrado: number;
  valorStock: number;
  gastos: number;
  /** ganancia − gastos */
  neto: number;
}

export interface Periodo {
  inicio: string;
  vendido: number;
  costo: number;
  ganancia: number;
  cobrado: number;
  pedidos: number;
  gastos: number;
  neto: number;
}

export interface ProductoVendido {
  productoId: number;
  nombre: string;
  presentacion: string | null;
  proveedor: string;
  categoria: string | null;
  unidades: number;
  vendido: number;
  costo: number;
  ganancia: number;
  pedidos: number;
  clientes: number;
  /** En cuántas semanas distintas del período se vendió. */
  semanas: number;
}

export interface Grupo {
  nombre: string;
  vendido: number;
  ganancia: number;
  pedidos: number;
}

export interface CambioCosto {
  productoId: number;
  nombre: string;
  presentacion: string | null;
  proveedor: string;
  costoAnterior: number;
  costoActual: number;
  variacionPorcentaje: number;
  unidadesVendidas: number;
}

export interface MasBarato {
  codigoBarras: string;
  nombre: string;
  proveedor: string;
  costo: number;
  otroProveedor: string;
  otroCosto: number;
  unidadesVendidas: number;
  ahorroPosible: number;
}

export interface EnStock {
  productoId: number;
  nombre: string;
  proveedor: string;
  cantidad: number;
  valorCosto: number;
  unidadesVendidas: number;
}

export interface Reporte {
  desde: string;
  hasta: string;
  agrupacion: Agrupacion;
  totales: Totales;
  serie: Periodo[];
  productos: ProductoVendido[];
  categorias: Grupo[];
  proveedores: Grupo[];
  clientes: Grupo[];
  vendedores: Grupo[];
  /** En "vendido" va lo cobrado y en "pedidos" la cantidad de cobros. */
  cobrosPorDestino: Grupo[];
  /** En "vendido" va lo gastado y en "pedidos" la cantidad de gastos. */
  gastosPorCategoria: Grupo[];
  cambiosDeCosto: CambioCosto[];
  masBaratoEnOtroProveedor: MasBarato[];
  stock: EnStock[];
}

export async function obtenerReporte(desde: string, hasta: string, agrupacion: Agrupacion): Promise<Reporte> {
  return (await apiClient.get<Reporte>('/api/reportes', { params: { desde, hasta, agrupacion } })).data;
}
