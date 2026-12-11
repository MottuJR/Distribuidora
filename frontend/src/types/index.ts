export type Rol = 'DUENO' | 'DEPOSITO' | 'VENDEDOR' | 'CLIENTE';

export const ROLES: { value: Rol; label: string }[] = [
  { value: 'DUENO', label: 'Dueño' },
  { value: 'DEPOSITO', label: 'Depósito' },
  { value: 'VENDEDOR', label: 'Vendedor' },
  { value: 'CLIENTE', label: 'Cliente' },
];

export interface Usuario {
  id: number;
  nombre: string;
  email: string;
  rol: Rol;
  activo: boolean;
}

export interface LoginResponse {
  token: string;
  tokenType: string;
  expiresInMinutes: number;
  usuario: Usuario;
}

export interface ApiErrorBody {
  timestamp: string;
  status: number;
  error: string;
  campos?: Record<string, string>;
}

export interface Proveedor {
  id: number;
  nombre: string;
  contacto: string | null;
  telefono: string | null;
  email: string | null;
  activo: boolean;
  /** Vende por unidad, no solo bulto cerrado (Baggio). */
  vendeSuelto: boolean;
  /** Margen propio (%): reemplaza al general para sus productos. null = usa el general. */
  margenPorcentaje: number | null;
}

export interface Categoria {
  id: number;
  nombre: string;
  margenPorcentaje: number | null;
  activo: boolean;
}

export type EstadoRevision = 'A_REVISAR' | 'REVISADO';

export type OrigenMargen = 'CLIENTE' | 'PRODUCTO' | 'CATEGORIA' | 'PROVEEDOR' | 'GENERAL';

export const ETIQUETA_ORIGEN_MARGEN: Record<OrigenMargen, string> = {
  CLIENTE: 'del cliente',
  PRODUCTO: 'propio',
  CATEGORIA: 'categoría',
  PROVEEDOR: 'proveedor',
  GENERAL: 'general',
};

export interface Producto {
  id: number;
  proveedorId: number;
  proveedorNombre: string;
  codigoBarras: string;
  nombre: string;
  nombreProveedor: string;
  presentacion: string | null;
  unidadesPorBulto: number;
  costoUnitario: number;
  rubro: string | null;
  categoriaId: number | null;
  categoriaNombre: string | null;
  margenPorcentaje: number | null;
  margenEfectivo: number;
  origenMargen: OrigenMargen;
  precioUnitario: number;
  precioBulto: number;
  estadoRevision: EstadoRevision;
  activo: boolean;
  /** Listas en PDF: el precio que manda el proveedor es por caja (true) o por unidad (false); null = no es de una lista en PDF. */
  precioPorBulto: boolean | null;
}

export type EstadoLista = 'VIGENTE' | 'RETIRADA' | 'DEPOSITO';

export interface ListaProveedor {
  id: number;
  proveedorId: number;
  proveedorNombre: string;
  nombreArchivo: string | null;
  estado: EstadoLista;
  fechaCarga: string;
  fechaRetiro: string | null;
  usuarioNombre: string | null;
  cantidadItems: number;
  /** Listas en PDF: productos a los que falta confirmar bulto y precio. */
  aConfirmar: number;
}

export interface FilaPrevia {
  rubro: string;
  numeroFila: number;
  productoId: number | null;
  codigoBarras: string;
  descripcion: string;
  nombreActual: string | null;
  nombreProveedorAnterior: string | null;
  presentacion: string | null;
  unidadesPorBulto: number;
  unidadesPorBultoAnterior: number | null;
  costoUnitario: number;
  costoAnterior: number | null;
}

export interface VistaPreviaLista {
  proveedorId: number;
  proveedorNombre: string;
  hojasLeidas: string[];
  totalFilas: number;
  nuevos: FilaPrevia[];
  cambiosPrecio: FilaPrevia[];
  cambiosNombre: FilaPrevia[];
  cambiosBulto: FilaPrevia[];
  sinCambios: number;
  noVienen: { productoId: number; codigoBarras: string; nombre: string }[];
  errores: { hoja: string; numeroFila: number; mensaje: string }[];
  reemplazaListaId: number | null;
  aConfirmar: number;
}

export interface ResultadoImportacion {
  lista: ListaProveedor;
  nuevos: number;
  actualizados: number;
  errores: number;
  listaRetiradaId: number | null;
  aConfirmar: number;
}

export interface ItemLista {
  itemId: number;
  listaId: number;
  productoId: number;
  proveedorId: number;
  proveedorNombre: string;
  codigoBarras: string;
  nombre: string;
  presentacion: string | null;
  unidadesPorBulto: number;
  precioUnitario: number;
  precioBulto: number;
  // null para el vendedor (no ve costos)
  costoUnitario: number | null;
  costoBulto: number | null;
  margenPorcentaje: number | null;
  origenMargen: OrigenMargen | null;
  rubro: string | null;
  categoriaId: number | null;
  categoriaNombre: string | null;
  estadoRevision: EstadoRevision;
  mejorCostoUnitario: number | null;
  proveedoresConMismoCodigo: number;
  pedidosCerrados: boolean;
  /** Listas en PDF: el precio como vino (por unidad o por caja). */
  precioLista: number | null;
  precioPorBulto: boolean | null;
  /** Falta confirmar bulto y precio: no se vende todavía. */
  aConfirmar: boolean;
}

export interface HistorialCosto {
  listaId: number;
  fechaCarga: string;
  descripcion: string;
  unidadesPorBulto: number;
  costoUnitario: number;
}

export interface Cliente {
  id: number;
  nombre: string;
  telefono: string | null;
  direccion: string | null;
  localidad: string | null;
  cuit: string | null;
  email: string | null;
  notas: string | null;
  activo: boolean;
}

export type EstadoPedido = 'PENDIENTE' | 'ENTREGADO' | 'CANCELADO';

export const ESTADOS_PEDIDO: Record<EstadoPedido, { label: string; color: string }> = {
  PENDIENTE: { label: 'Pendiente', color: 'blue' },
  ENTREGADO: { label: 'Entregado', color: 'green' },
  CANCELADO: { label: 'Cancelado', color: 'default' },
};

export interface ItemPedido {
  id: number;
  /** null en las líneas que salen del depósito. */
  itemListaId: number | null;
  productoId: number;
  desdeStock: boolean;
  codigoBarras: string;
  proveedorNombre: string;
  descripcion: string;
  presentacion: string | null;
  unidadesPorBulto: number;
  bultos: number;
  unidades: number;
  cantidadTotal: number;
  precioUnitario: number;
  subtotal: number;
  /** El que calculó el sistema; el dueño puede poner uno propio (precioManual) y/o un descuento, solo en este pedido. */
  precioLista: number;
  precioManual: number | null;
  descuentoPorcentaje: number;
}

export interface Pedido {
  id: number;
  clienteId: number;
  clienteNombre: string;
  vendedorId: number;
  vendedorNombre: string;
  estado: EstadoPedido;
  fecha: string;
  fechaEntrega: string | null;
  observaciones: string | null;
  total: number;
  /** Costo al proveedor (sin margen). Viene en los listados y es null para el vendedor. */
  costoTotal: number | null;
  cantidadItems: number;
  items: ItemPedido[];
  /** Lo que no vino del mayorista y se sacó del pedido (solo en el detalle). */
  faltantes: Faltante[];
  /** Lo que se rompió en el reparto y se sacó del pedido (solo en el detalle). */
  roturas: Rotura[];
}

/** Se rompió en el reparto: se le sacó al pedido y cuenta como pérdida al costo (costoTotal solo para el dueño). */
export interface Rotura {
  id: number;
  clave: string;
  descripcion: string;
  presentacion: string | null;
  unidades: number;
  precioUnitario: number;
  subtotal: number;
  costoTotal: number | null;
  motivo: string;
  usuarioNombre: string | null;
  fecha: string;
}

export interface CuentaDestino {
  id: number;
  nombre: string;
  titular: string | null;
  aliasCbu: string | null;
  activa: boolean;
  /** De qué socio es; null = de la distribuidora. */
  socioId: number | null;
}

/** Socio de la distribuidora. saldo: + nos debe, − le debemos (0 si es dueño). */
export interface Socio {
  id: number;
  nombre: string;
  telefono: string | null;
  notas: string | null;
  esDueno: boolean;
  activo: boolean;
  cuentas: string[];
  cobradoEnCuentas: number;
  saldo: number;
}

export type TipoMovimientoSocio = 'PRESTAMO' | 'DEVOLUCION' | 'ENTREGA_COBRADO' | 'PAGO_GASTO';

/** Fila de la cuenta de un socio: debe suma a lo que nos debe, haber a lo que le debemos. */
export interface MovimientoSocio {
  fecha: string;
  origen: 'COBRO' | 'GASTO' | TipoMovimientoSocio;
  movimientoId: number | null;
  referenciaId: number | null;
  descripcion: string;
  medio: TipoMedio;
  debe: number;
  haber: number;
  saldo: number | null;
  usuarioNombre: string;
  anulado: boolean;
  motivoAnulacion: string | null;
  /** El de la transferencia (del cobro o del movimiento a mano), si se adjuntó. */
  comprobanteId: number | null;
}

export interface CuentaSocio {
  socio: Socio;
  movimientos: MovimientoSocio[];
}

export type TipoMedio = 'EFECTIVO' | 'TRANSFERENCIA';

export interface MedioCobro {
  id: number;
  tipo: TipoMedio;
  monto: number;
  cuentaDestinoId: number | null;
  cuentaDestinoNombre: string | null;
  comprobanteId: number | null;
  /** Parte anulada sola (o con el cobro entero): no cuenta. */
  anulado: boolean;
  motivoAnulacion: string | null;
  anuladoPorNombre: string | null;
}

export interface Cobro {
  id: number;
  clienteId: number;
  clienteNombre: string;
  pedidoId: number | null;
  usuarioId: number;
  usuarioNombre: string;
  fecha: string;
  total: number;
  observaciones: string | null;
  anulado: boolean;
  motivoAnulacion: string | null;
  fechaAnulacion: string | null;
  anuladoPorNombre: string | null;
  medios: MedioCobro[];
}

/** saldo > 0: el cliente debe. saldo < 0: tiene saldo a favor. */
export interface SaldoCliente {
  clienteId: number;
  totalEntregado: number;
  totalCobrado: number;
  totalNotasCredito: number;
  saldo: number;
}

export interface MovimientoCuenta {
  fecha: string;
  tipo: 'PEDIDO' | 'COBRO' | 'NOTA_CREDITO';
  referenciaId: number;
  descripcion: string;
  debe: number;
  haber: number;
  saldo: number;
  /** En un cobro, quién cobró; en un pedido, quién lo vendió. */
  usuarioNombre: string;
  /** Cobro anulado: se muestra tachado y no cuenta en el saldo. */
  anulado: boolean;
  motivoAnulacion: string | null;
}

export interface CuentaCorriente {
  saldo: SaldoCliente;
  movimientos: MovimientoCuenta[];
}

/** Lo pedido de un producto entre todos los pedidos de la semana, pasado a bultos. */
export interface BultoConsolidado {
  itemListaId: number;
  productoId: number;
  nombre: string;
  presentacion: string | null;
  proveedorNombre: string;
  unidadesPorBulto: number;
  unidadesPedidas: number;
  bultosCompletos: number;
  unidadesSueltas: number;
  faltanParaCerrar: number;
  cantidadPedidos: number;
  pedidosCerrados: boolean;
  /** Cada pedido con lo que pidió (al vendedor, solo los suyos). */
  quienes: QuienPidio[];
}

export interface QuienPidio {
  pedidoId: number;
  clienteNombre: string;
  bultos: number;
  unidades: number;
  cantidadTotal: number;
}

export type EstadoCompra = 'BORRADOR' | 'CONFIRMADA' | 'RECIBIDA';
export type DestinoExtra = 'STOCK' | 'DEVUELTO';

export interface ListaSemana {
  proveedorId: number;
  proveedorNombre: string;
  listaId: number;
  fechaCarga: string;
  pedidosCerrados: boolean;
  fechaCierre: string | null;
  productosPedidos: number;
  unidadesPedidas: number;
  compraId: number | null;
  compraEstado: EstadoCompra | null;
}

export interface LineaDeItem {
  itemListaId: number;
  pedidoId: number;
  clienteNombre: string;
  cantidadTotal: number;
  estado: EstadoPedido;
  fecha: string;
}

/** diferencia = compradas - pedidas: > 0 sobra (va a stock), < 0 falta (hay que bajar pedidos). */
export interface ItemCompra {
  itemListaId: number;
  codigoBarras: string;
  nombre: string;
  presentacion: string | null;
  rubro: string | null;
  unidadesPorBulto: number;
  unidadesPedidas: number;
  bultosSugeridos: number;
  bultos: number;
  unidadesCompradas: number;
  diferencia: number;
  costoUnitario: number;
  costoTotal: number;
  pedidos: LineaDeItem[];
  /** null = todavía no se cargó lo que llegó. */
  unidadesRecibidas: number | null;
  /** Precio por unidad del remito (null = el de la lista). */
  costoRemito: number | null;
  destinoExtra: DestinoExtra | null;
  /** Lo pedido por los clientes que no llegó (hay que sacárselo a algún pedido). */
  faltaParaClientes: number;
  /** Lo que llegó por encima de lo comprado. */
  extra: number;
  aStock: number;
  /** Proveedores que venden por unidad: unidades sueltas además de los bultos. */
  unidadesSueltas: number;
  sueltasSugeridas: number;
  productoId: number;
  /** Lo que el proveedor cobró en el remito y no mandó (va a la nota de crédito). */
  cobradoSinMandar: number;
}

/** Nota de crédito de un proveedor: lo que cobró en el remito de una compra y no mandó. */
export interface NotaCreditoProveedor {
  id: number;
  proveedorId: number;
  proveedorNombre: string;
  /** La compra que la generó. */
  compraId: number;
  fecha: string;
  total: number;
  /** En qué compra se descontó (null = todavía a favor). */
  compraAplicadaId: number | null;
  aplicadaEl: string | null;
  items: {
    productoId: number;
    descripcion: string;
    presentacion: string | null;
    unidades: number;
    precioUnitario: number;
    subtotal: number;
  }[];
}

export interface Compra {
  id: number;
  proveedorId: number;
  proveedorNombre: string;
  listaId: number;
  estado: EstadoCompra;
  fecha: string;
  usuarioNombre: string | null;
  fechaConfirmada: string | null;
  tieneExcelOriginal: boolean;
  totalBultos: number;
  totalCosto: number | null;
  unidadesSobrantes: number;
  unidadesFaltantes: number;
  items: ItemCompra[];
  fechaRecibida: string | null;
  remitoNumero: string | null;
  remitoTotal: number | null;
  tieneRemitoPdf: boolean;
  recepcionIniciada: boolean;
  totalRecibido: number | null;
  /** Productos que faltan resolver para cerrar la recepción. */
  pendientes: number;
  sinProducto: RemitoSinProducto[];
  faltantes: Faltante[];
  /** El proveedor vende por unidad: se compran unidades sueltas. */
  vendeSuelto: boolean;
  /** Compra para el depósito: productos cargados a mano; todo lo que llega va al stock. */
  deposito: boolean;
  /** La nota de crédito que generó esta compra (lo cobrado y no mandado). */
  notaCredito: NotaCreditoProveedor | null;
  /** Notas del proveedor (de otras compras) que se pueden aplicar en esta. */
  creditosDisponibles: NotaCreditoProveedor[];
  notasAplicadas: NotaCreditoProveedor[];
  /** Total del remito (o lo recibido, o lo estimado) menos las notas aplicadas. */
  totalAPagar: number | null;
}

/** Renglón del remito que no está en la lista del proveedor. */
export interface RemitoSinProducto {
  id: number;
  codigos: string;
  descripcion: string;
  unidadesPorBulto: number;
  bultos: number;
  precioUnitario: number;
  /** Un producto del proveedor con alguno de esos códigos (no está en la lista de la semana). */
  sugeridoId: number | null;
  sugeridoNombre: string | null;
}

/** Lo que se le sacó a un pedido porque el mayorista no lo entregó. */
export interface Faltante {
  id: number;
  pedidoId: number;
  clienteNombre: string;
  itemListaId: number;
  descripcion: string;
  presentacion: string | null;
  unidades: number;
  precioUnitario: number;
  subtotal: number;
}

/** Producto en el depósito propio. Costos en null para el vendedor. */
export interface ItemStock {
  productoId: number;
  codigoBarras: string;
  nombre: string;
  presentacion: string | null;
  proveedorNombre: string;
  unidadesPorBulto: number;
  cantidad: number;
  costoUnitario: number | null;
  valorCosto: number | null;
  precioUnitario: number;
  precioBulto: number;
  enListaDeLaSemana: boolean;
  actualizado: string;
}

export type TipoMovimientoStock = 'COMPRA' | 'PEDIDO' | 'AJUSTE' | 'CONSUMO' | 'DEVOLUCION';

/** Qué fue un ajuste de stock: pérdidas y diferencias de conteo cuentan como gasto al costo; el resto no. */
export type TipoAjusteStock = 'PERDIDA' | 'FALTANTE' | 'SOBRANTE' | 'STOCK_INICIAL' | 'ERROR_CARGA';

export interface MovimientoStock {
  id: number;
  fecha: string;
  tipo: TipoMovimientoStock;
  cantidad: number;
  saldo: number;
  compraId: number | null;
  pedidoId: number | null;
  motivo: string | null;
  usuarioNombre: string | null;
  tipoAjuste: TipoAjusteStock | null;
}

export type MotivoNotaCredito = 'DEVOLUCION' | 'MERCADERIA_DANADA' | 'DESCUENTO' | 'ERROR_PRECIO' | 'OTRO';

/** Lo devuelto vuelve al depósito (se puede vender) o se pierde (pérdida de mercadería al costo). */
export type DestinoDevolucion = 'DEPOSITO' | 'PERDIDA';

export interface ItemNotaCredito {
  clave: string;
  descripcion: string;
  presentacion: string | null;
  unidades: number;
  precioUnitario: number;
  subtotal: number;
  destino: DestinoDevolucion;
}

export interface NotaCredito {
  id: number;
  clienteId: number;
  clienteNombre: string;
  clienteDireccion: string | null;
  clienteCuit: string | null;
  pedidoId: number | null;
  fecha: string;
  motivo: MotivoNotaCredito;
  motivoEtiqueta: string;
  detalle: string | null;
  montoLibre: number;
  total: number;
  usuarioNombre: string;
  anulada: boolean;
  motivoAnulacion: string | null;
  items: ItemNotaCredito[];
}

/** Una línea de un pedido entregado y cuánto todavía se puede devolver. */
export interface LineaAcreditable {
  clave: string;
  descripcion: string;
  presentacion: string | null;
  vendidas: number;
  disponibles: number;
  precioUnitario: number;
}
