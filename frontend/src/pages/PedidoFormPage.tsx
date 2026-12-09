import { useEffect, useMemo, useRef, useState } from 'react';
import type { InputRef } from 'antd';
import {
  Alert, Button, Card, Empty, Flex, Input, InputNumber, Modal, Popconfirm, Select, Space, Spin, Table, Tag, Tooltip, Typography, message,
} from 'antd';
import { DeleteOutlined, FileExcelOutlined, FileTextOutlined, InboxOutlined, PlusOutlined, SearchOutlined, SyncOutlined, WarningOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { useNavigate, useParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { catalogoDeLaSemana } from '../api/listas';
import { listarClientes } from '../api/clientes';
import { actualizarPedido, bultosDeLaSemana, crearPedido, deshacerRotura, obtenerPedido, preciosActuales } from '../api/pedidos';
import { RoturaModal, type LineaRota } from '../components/RoturaModal';
import { PrecioEspecial } from '../components/PrecioEspecial';
import { precioFinal } from '../utils/precio';
import { NotaCreditoModal } from '../components/NotaCreditoModal';
import { stockDisponible } from '../api/stock';
import { BultosAbiertos } from '../components/BultosAbiertos';
import { ItemMovil } from '../components/ItemMovil';
import { useEsCelular } from '../hooks/useEsCelular';
import { aBultos } from '../utils/bultos';
import { mensajeDeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ESTADOS_PEDIDO, type BultoConsolidado, type Cliente, type ItemLista, type ItemStock, type Pedido } from '../types';
import { formatearPesos, normalizar } from '../utils/formato';

/** Una línea es de la lista de la semana (itemListaId) o del depósito propio (productoStockId). */
interface Linea {
  clave: string;
  itemListaId: number | null;
  productoStockId: number | null;
  descripcion: string;
  presentacion: string | null;
  proveedorNombre: string;
  unidadesPorBulto: number;
  /** El que se cobra: (precioManual o precioLista) menos el descuento. */
  precioUnitario: number;
  bultos: number;
  unidades: number;
  /** Precio del sistema; el dueño puede poner uno propio y/o un descuento en %, solo para este pedido. */
  precioLista: number;
  precioManual: number | null;
  descuento: number;
}

/** La línea con otro precio de lista (cliente nuevo, recalcular): conserva el precio propio y el descuento. */
const conPrecioLista = (l: Linea, precioLista: number): Linea =>
  ({ ...l, precioLista, precioUnitario: precioFinal(precioLista, l.precioManual, l.descuento) });

const MAX_RESULTADOS = 20;

const claveLista = (itemListaId: number) => `L${itemListaId}`;
const claveStock = (productoId: number) => `S${productoId}`;

/** "En la semana: 13 u. = 1 bulto + 1 u. (faltan 11 para cerrar)" */
function NotaBulto({ b }: { b?: BultoConsolidado }) {
  if (!b) return null;
  const texto = `En la semana: ${b.unidadesPedidas} u. = ${b.bultosCompletos} ${b.bultosCompletos === 1 ? 'bulto' : 'bultos'}`;
  return (
    <div style={{ fontSize: 12 }}>
      {b.faltanParaCerrar === 0 ? (
        <Typography.Text type="success">{texto} {b.bultosCompletos === 1 ? 'justo' : 'justos'}</Typography.Text>
      ) : (
        <Typography.Text type="warning">
          {texto} + {b.unidadesSueltas} u. (faltan {b.faltanParaCerrar} para cerrar)
        </Typography.Text>
      )}
    </div>
  );
}

/** Las líneas del formulario a partir de un pedido guardado (con el precio con que se tomó). */
function lineasDe(p: Pedido): Linea[] {
  return p.items.map((i) => ({
    clave: i.desdeStock ? claveStock(i.productoId) : claveLista(i.itemListaId!),
    itemListaId: i.itemListaId,
    productoStockId: i.desdeStock ? i.productoId : null,
    descripcion: i.descripcion,
    presentacion: i.presentacion,
    proveedorNombre: i.proveedorNombre,
    unidadesPorBulto: i.unidadesPorBulto,
    precioUnitario: i.precioUnitario,
    bultos: i.bultos,
    unidades: i.unidades,
    precioLista: i.precioLista,
    precioManual: i.precioManual,
    descuento: i.descuentoPorcentaje,
  }));
}

interface Borrador {
  clienteId?: number;
  observaciones: string;
  lineas: Linea[];
  recalcularPrecios?: boolean;
}

function leerBorrador(clave: string): Borrador | null {
  try {
    const raw = localStorage.getItem(clave);
    return raw ? (JSON.parse(raw) as Borrador) : null;
  } catch {
    return null;
  }
}

export function PedidoFormPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { hasRole, usuario } = useAuth();
  const pedidoId = id && id !== 'nuevo' ? Number(id) : null;
  const esCelular = useEsCelular();

  const [cargando, setCargando] = useState(true);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [semana, setSemana] = useState<ItemLista[]>([]);
  const [clientes, setClientes] = useState<Cliente[]>([]);
  const [clienteId, setClienteId] = useState<number>();
  const [observaciones, setObservaciones] = useState('');
  const [lineas, setLineas] = useState<Linea[]>([]);
  const [busqueda, setBusqueda] = useState('');
  const [guardando, setGuardando] = useState(false);
  // Lo que se va cargando queda guardado en el navegador: si se corta la sesión o se cierra la página,
  // al volver a entrar se recupera. Se borra al guardar el pedido o al tocar "Volver".
  const claveBorrador = `borrador_pedido_${usuario?.id ?? 0}_${pedidoId ?? "nuevo"}`;
  const [borradorListo, setBorradorListo] = useState(false);
  // "Recalcular precios" (dueño): los precios de hoy se guardan junto con el pedido.
  const [recalcularAlGuardar, setRecalcularAlGuardar] = useState(false);

  // Precio propio y descuento por línea: solo el dueño.
  const esDueno = hasRole('DUENO');
  const editable = hasRole('DUENO', 'VENDEDOR') && (!pedido || pedido.estado === 'PENDIENTE');
  // "Se rompió en el reparto" se guarda en el momento: solo sobre lo ya guardado y sin cambios a medio cargar.
  const [rompiendo, setRompiendo] = useState<LineaRota | null>(null);
  // Lo que se devolvió o vino mal después de entregar: nota de crédito (por ahora solo el dueño).
  const [haciendoNota, setHaciendoNota] = useState(false);
  const hayCambios = !pedido || recalcularAlGuardar || clienteId !== pedido.clienteId
    || observaciones !== (pedido.observaciones ?? '') || JSON.stringify(lineas) !== JSON.stringify(lineasDe(pedido));

  // Lo pedido en la semana por todos los clientes (ya guardado), para los bultos abiertos.
  const [bultosGuardados, setBultosGuardados] = useState<BultoConsolidado[]>([]);
  // Lo que hay en el depósito propio (sin contar lo que este pedido ya se llevó).
  const [deposito, setDeposito] = useState<ItemStock[]>([]);
  const [busquedaStock, setBusquedaStock] = useState('');

  useEffect(() => {
    Promise.all([
      catalogoDeLaSemana(),
      listarClientes(),
      pedidoId ? obtenerPedido(pedidoId) : Promise.resolve(null),
      bultosDeLaSemana(),
      stockDisponible(),
    ])
      .then(([items, cs, p, bs, st]) => {
        setDeposito(st);
        setSemana(items);
        setClientes(cs);
        setBultosGuardados(bs);
        if (p) {
          setPedido(p);
          setClienteId(p.clienteId);
          setObservaciones(p.observaciones ?? '');
          setLineas(lineasDe(p));
        }
        const borrador = leerBorrador(claveBorrador);
        if (borrador && (!p || p.estado === 'PENDIENTE')) {
          setClienteId(borrador.clienteId);
          setObservaciones(borrador.observaciones);
          // Un borrador de antes del precio especial no trae esos campos.
          setLineas(borrador.lineas.map((l) => ({ ...l, precioLista: l.precioLista ?? l.precioUnitario,
            precioManual: l.precioManual ?? null, descuento: l.descuento ?? 0 })));
          setRecalcularAlGuardar(!!borrador.recalcularPrecios);
          message.info('Se recuperó el pedido que estabas cargando');
        }
        setBorradorListo(true);
      })
      .catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar el pedido')))
      .finally(() => setCargando(false));
  }, [pedidoId]);

  // Los precios dependen del cliente (márgenes especiales por proveedor, ej. EMACOR): al elegirlo se traen
  // sus precios y las líneas todavía no guardadas toman el precio nuevo (las guardadas conservan el suyo).
  useEffect(() => {
    if (cargando || !clienteId) return;
    let vigente = true;
    Promise.all([catalogoDeLaSemana(clienteId), stockDisponible(clienteId)])
      .then(([items, st]) => {
        if (!vigente) return;
        setSemana(items);
        setDeposito(st);
        const guardadas = new Set((pedido?.items ?? [])
          .map((i) => (i.desdeStock ? claveStock(i.productoId) : claveLista(i.itemListaId!))));
        setLineas((ls) => ls.map((l) => {
          if (guardadas.has(l.clave)) return l;
          const precio = l.itemListaId != null
            ? items.find((i) => i.itemId === l.itemListaId)?.precioUnitario
            : st.find((x) => x.productoId === l.productoStockId)?.precioUnitario;
          return precio != null && precio !== l.precioLista ? conPrecioLista(l, precio) : l;
        }));
      })
      .catch(() => undefined);
    return () => { vigente = false; };
  }, [cargando, clienteId, pedido]);

  useEffect(() => {
    if (!borradorListo) return;
    if ((!clienteId && !observaciones && lineas.length === 0) || (pedido && !hayCambios)) {
      localStorage.removeItem(claveBorrador);
    } else {
      localStorage.setItem(claveBorrador, JSON.stringify({ clienteId, observaciones, lineas, recalcularPrecios: recalcularAlGuardar }));
    }
  }, [borradorListo, claveBorrador, clienteId, observaciones, lineas, recalcularAlGuardar, pedido, hayCambios]);

  function abrirRotura(l: Linea) {
    if (hayCambios) {
      message.warning('Primero guardá los cambios del pedido');
      return;
    }
    setRompiendo({ clave: l.clave, descripcion: l.descripcion, total: l.bultos * l.unidadesPorBulto + l.unidades,
      precioUnitario: l.precioUnitario });
  }

  function alCambiarElPedido(p: Pedido) {
    setPedido(p);
    setLineas(lineasDe(p));
  }

  async function deshacer(roturaId: number) {
    try {
      alCambiarElPedido(await deshacerRotura(roturaId));
      message.success('Las unidades volvieron al pedido');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo deshacer'));
    }
  }

  // Solo sobre un pedido ya guardado: lo que se rompió en el reparto se saca en el momento.
  const botonRotura = (l: Linea) => pedido?.estado === 'PENDIENTE' && editable
    && pedido.items.some((i) => (i.desdeStock ? claveStock(i.productoId) : claveLista(i.itemListaId!)) === l.clave) && (
    <Tooltip title="Se rompió en el reparto">
      <Button type="text" icon={<WarningOutlined />} onClick={() => abrirRotura(l)} />
    </Tooltip>
  );

  function volver() {
    localStorage.removeItem(claveBorrador);
    navigate('/pedidos');
  }

  const resultados = useMemo(() => {
    const texto = normalizar(busqueda.trim());
    if (texto.length < 2) return [];
    const palabras = texto.split(/\s+/);
    return semana
      .filter((i) => {
        const nombre = normalizar(i.nombre + ' ' + (i.presentacion ?? ''));
        return i.codigoBarras.includes(texto) || palabras.every((p) => nombre.includes(p));
      })
      .slice(0, MAX_RESULTADOS);
  }, [semana, busqueda]);

  const enPedido = new Set(lineas.map((l) => l.clave));

  const resultadosStock = useMemo(() => {
    const texto = normalizar(busquedaStock.trim());
    const palabras = texto.split(/\s+/);
    return deposito.filter((s) => {
      const nombre = normalizar(s.nombre + ' ' + (s.presentacion ?? '') + ' ' + s.proveedorNombre);
      return !texto || s.codigoBarras.includes(texto) || palabras.every((p) => nombre.includes(p));
    });
  }, [deposito, busquedaStock]);

  /** Hasta cuánto puede llevarse este pedido del depósito: lo que hay más lo que ya tenía guardado. */
  function maximoStock(productoId: number) {
    const hay = deposito.find((s) => s.productoId === productoId)?.cantidad ?? 0;
    const guardado = pedido && pedido.estado === 'PENDIENTE'
      ? pedido.items.find((i) => i.desdeStock && i.productoId === productoId)?.cantidadTotal ?? 0
      : 0;
    return hay + guardado;
  }

  // Al tocar "Agregar" se abre una ventana para cargar ahí mismo los bultos y unidades que pide el
  // cliente (antes entraba con 0 y había que completarlo después en la lista del pedido).
  const [agregando, setAgregando] = useState<Linea | null>(null);
  const [cantBultos, setCantBultos] = useState<number | null>(null);
  const [cantUnidades, setCantUnidades] = useState<number | null>(null);
  const busquedaRef = useRef<InputRef>(null);

  function abrirCantidad(linea: Linea) {
    setCantBultos(null);
    setCantUnidades(null);
    setAgregando(linea);
  }

  function agregarStock(s: ItemStock) {
    abrirCantidad({
      clave: claveStock(s.productoId),
      itemListaId: null,
      productoStockId: s.productoId,
      descripcion: s.nombre,
      presentacion: s.presentacion,
      proveedorNombre: s.proveedorNombre,
      unidadesPorBulto: s.unidadesPorBulto,
      precioUnitario: s.precioUnitario,
      bultos: 0,
      unidades: 0,
      precioLista: s.precioUnitario,
      precioManual: null,
      descuento: 0,
    });
  }

  function agregar(item: ItemLista) {
    abrirCantidad({
      clave: claveLista(item.itemId),
      itemListaId: item.itemId,
      productoStockId: null,
      descripcion: item.nombre,
      presentacion: item.presentacion,
      proveedorNombre: item.proveedorNombre,
      unidadesPorBulto: item.unidadesPorBulto,
      precioUnitario: item.precioUnitario,
      bultos: 0,
      unidades: 0,
      precioLista: item.precioUnitario,
      precioManual: null,
      descuento: 0,
    });
  }

  const cantidadAgregando = agregando ? (cantBultos ?? 0) * agregando.unidadesPorBulto + (cantUnidades ?? 0) : 0;
  const maximoAgregando = agregando?.productoStockId != null ? maximoStock(agregando.productoStockId) : null;

  function confirmarAgregar() {
    if (!agregando) return;
    if (cantidadAgregando === 0) {
      message.warning('Poné cuántos bultos o unidades lleva');
      return;
    }
    if (maximoAgregando != null && cantidadAgregando > maximoAgregando) {
      message.warning(`En el depósito hay ${maximoAgregando} u.`);
      return;
    }
    const linea = { ...agregando, bultos: cantBultos ?? 0, unidades: cantUnidades ?? 0 };
    setLineas((ls) => [...ls, linea]);
    setAgregando(null);
    message.success(`${linea.descripcion}: ${cantidadAgregando} u. agregadas`);
    // Para seguir cargando: la búsqueda queda seleccionada, se escribe encima el próximo producto.
    if (linea.itemListaId != null && !esCelular) setTimeout(() => busquedaRef.current?.select(), 300);
  }

  function cambiarPrecio(clave: string, precioManual: number | null, descuento: number) {
    setLineas((ls) => ls.map((l) => (l.clave === clave
      ? { ...l, precioManual, descuento, precioUnitario: precioFinal(l.precioLista, precioManual, descuento) } : l)));
  }

  function cambiar(clave: string, campo: 'bultos' | 'unidades', valor: number | null) {
    setLineas((ls) => ls.map((l) => (l.clave === clave ? { ...l, [campo]: valor ?? 0 } : l)));
  }

  const cantidad = (l: Linea) => l.bultos * l.unidadesPorBulto + l.unidades;
  const total = lineas.reduce((s, l) => s + cantidad(l) * l.precioUnitario, 0);
  const lineasVacias = lineas.filter((l) => cantidad(l) === 0).length;
  const excedidas = lineas.filter((l) => l.productoStockId != null && cantidad(l) > maximoStock(l.productoStockId));
  // Los bultos abiertos son solo de la lista semanal (lo del depósito no se le compra al proveedor).
  const lineasLista = lineas.filter((l): l is Linea & { itemListaId: number } => l.itemListaId != null);

  // Bultos de la semana contando lo que se está anotando ahora: a lo ya guardado se le resta lo que
  // este pedido tenía guardado (si se está editando) y se le suma lo que tiene en pantalla.
  const bultosConEstePedido = useMemo(() => {
    const guardadoEnEste = new Map<number, number>();
    if (pedido && pedido.estado !== 'CANCELADO') {
      for (const i of pedido.items) if (i.itemListaId != null) guardadoEnEste.set(i.itemListaId, i.cantidadTotal);
    }
    const porItem = new Map(bultosGuardados.map((b) => [b.itemListaId, { ...b }]));
    for (const l of lineasLista) {
      const anterior = guardadoEnEste.get(l.itemListaId) ?? 0;
      const base = porItem.get(l.itemListaId);
      if (base) {
        base.unidadesPedidas += cantidad(l) - anterior;
        if (anterior === 0 && cantidad(l) > 0) base.cantidadPedidos += 1;
      } else if (cantidad(l) > 0) {
        porItem.set(l.itemListaId, {
          itemListaId: l.itemListaId, productoId: 0, nombre: l.descripcion, presentacion: l.presentacion,
          proveedorNombre: l.proveedorNombre, unidadesPorBulto: l.unidadesPorBulto, unidadesPedidas: cantidad(l),
          bultosCompletos: 0, unidadesSueltas: 0, faltanParaCerrar: 0, cantidadPedidos: 1, pedidosCerrados: false, quienes: [],
        });
      }
    }
    // Líneas que se sacaron del pedido en pantalla: restar lo que tenían guardado.
    for (const [itemListaId, anterior] of guardadoEnEste) {
      const base = porItem.get(itemListaId);
      if (base && !lineasLista.some((l) => l.itemListaId === itemListaId)) {
        base.unidadesPedidas -= anterior;
        base.cantidadPedidos -= 1;
      }
    }
    return new Map([...porItem].filter(([, b]) => b.unidadesPedidas > 0).map(([k, b]) => [k, aBultos(b)]));
  }, [bultosGuardados, lineasLista, pedido]);

  /** Suma a este pedido las unidades que faltan para cerrar el bulto. */
  function completar(fila: BultoConsolidado) {
    const existente = lineas.find((l) => l.itemListaId === fila.itemListaId);
    if (existente) {
      cambiar(existente.clave, 'unidades', existente.unidades + fila.faltanParaCerrar);
    } else {
      const item = semana.find((i) => i.itemId === fila.itemListaId);
      if (!item) {
        message.warning('Ese producto ya no está en la lista de la semana');
        return;
      }
      setLineas((ls) => [...ls, {
        clave: claveLista(item.itemId),
        itemListaId: item.itemId,
        productoStockId: null,
        descripcion: item.nombre,
        presentacion: item.presentacion,
        proveedorNombre: item.proveedorNombre,
        unidadesPorBulto: item.unidadesPorBulto,
        precioUnitario: item.precioUnitario,
        bultos: 0,
        unidades: fila.faltanParaCerrar,
        precioLista: item.precioUnitario,
        precioManual: null,
        descuento: 0,
      }]);
    }
    message.success(`Agregadas ${fila.faltanParaCerrar} u. de ${fila.nombre}: bulto completo`);
  }

  // Solo el dueño, en un pedido pendiente ya guardado: las líneas toman en pantalla el precio de hoy (por
  // ejemplo, después de cargarle al cliente un margen especial). Se guarda recién con "Guardar cambios";
  // con "Volver" queda como estaba.
  const [recalculando, setRecalculando] = useState(false);
  async function recalcular() {
    if (!pedidoId) return;
    setRecalculando(true);
    try {
      const precios = new Map((await preciosActuales(pedidoId)).map((p) => [p.clave, p.precioUnitario]));
      const nuevas = lineas.map((l) => (precios.has(l.clave) ? conPrecioLista(l, precios.get(l.clave)!) : l));
      const nuevoTotal = nuevas.reduce((s, l) => s + cantidad(l) * l.precioUnitario, 0);
      setLineas(nuevas);
      setRecalcularAlGuardar(true);
      if (Math.abs(nuevoTotal - total) < 0.005) {
        message.info('Los precios ya estaban al día');
      } else {
        message.success(`Precios de hoy: ${formatearPesos(total)} → ${formatearPesos(nuevoTotal)}. Tocá "Guardar cambios" para que queden.`, 6);
      }
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudieron recalcular los precios'));
    } finally {
      setRecalculando(false);
    }
  }

  async function guardar() {
    if (!clienteId) {
      message.warning('Elegí el cliente');
      return;
    }
    if (lineas.length === 0 || lineasVacias > 0) {
      message.warning(lineas.length === 0 ? 'Agregá productos al pedido' : 'Hay productos sin cantidad');
      return;
    }
    if (excedidas.length > 0) {
      message.warning(`Del depósito no alcanza: ${excedidas.map((l) => l.descripcion).join(', ')}`);
      return;
    }
    setGuardando(true);
    const payload = {
      clienteId,
      observaciones: observaciones.trim() || null,
      recalcularPrecios: recalcularAlGuardar || undefined,
      items: lineas.map((l) => ({
        itemListaId: l.itemListaId, productoStockId: l.productoStockId, bultos: l.bultos, unidades: l.unidades,
        // Solo el dueño pone precio propio o descuento (de otro usuario el backend lo ignora).
        ...(esDueno ? { precioUnitario: l.precioManual, descuentoPorcentaje: l.descuento } : {}),
      })),
    };
    try {
      const guardado = pedidoId ? await actualizarPedido(pedidoId, payload) : await crearPedido(payload);
      localStorage.removeItem(claveBorrador);
      message.success(`Pedido N° ${guardado.id} guardado por ${formatearPesos(guardado.total)}`);
      navigate('/pedidos');
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar el pedido'));
    } finally {
      setGuardando(false);
    }
  }

  const columnasResultados: ColumnsType<ItemLista> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
    },
    { title: 'Presentación', dataIndex: 'presentacion', render: (v) => v ?? '—' },
    { title: 'Proveedor', dataIndex: 'proveedorNombre' },
    { title: 'U. x bulto', dataIndex: 'unidadesPorBulto', align: 'right' },
    { title: 'Precio unidad', dataIndex: 'precioUnitario', align: 'right', render: formatearPesos },
    { title: 'Precio bulto', dataIndex: 'precioBulto', align: 'right', render: formatearPesos },
    {
      width: 110,
      render: (_, i) =>
        enPedido.has(claveLista(i.itemId)) ? (
          <Typography.Text type="secondary">Agregado</Typography.Text>
        ) : i.pedidosCerrados ? (
          <Tag>Pedidos cerrados</Tag>
        ) : (
          <Button size="small" icon={<PlusOutlined />} onClick={() => agregar(i)}>Agregar</Button>
        ),
    },
  ];

  const columnasStock: ColumnsType<ItemStock> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (n: string, s) => (
        <>
          <div>{n}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[s.presentacion, s.proveedorNombre, `bulto x ${s.unidadesPorBulto}`].filter(Boolean).join(' · ')}
          </Typography.Text>
        </>
      ),
    },
    { title: 'Hay', dataIndex: 'cantidad', align: 'right', render: (c: number) => <b>{c} u.</b> },
    { title: 'Precio unidad', dataIndex: 'precioUnitario', align: 'right', render: formatearPesos },
    {
      width: 110,
      render: (_, s) =>
        enPedido.has(claveStock(s.productoId)) ? (
          <Typography.Text type="secondary">Agregado</Typography.Text>
        ) : (
          <Button size="small" icon={<PlusOutlined />} onClick={() => agregarStock(s)}>Agregar</Button>
        ),
    },
  ];

  const columnasLineas: ColumnsType<Linea> = [
    {
      title: 'Producto',
      dataIndex: 'descripcion',
      render: (d: string, l) => (
        <>
          <div>{d}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[l.presentacion, l.proveedorNombre, `bulto x ${l.unidadesPorBulto}`].filter(Boolean).join(' · ')}
          </Typography.Text>
          {l.productoStockId != null ? (
            <div style={{ fontSize: 12 }}>
              <Tag color="purple" icon={<InboxOutlined />}>Del depósito</Tag>
              <Typography.Text type={cantidad(l) > maximoStock(l.productoStockId) ? 'danger' : 'secondary'}>
                hay {maximoStock(l.productoStockId)} u.
              </Typography.Text>
            </div>
          ) : (
            <NotaBulto b={bultosConEstePedido.get(l.itemListaId!)} />
          )}
        </>
      ),
    },
    {
      title: 'Bultos',
      width: 100,
      render: (_, l) => (
        <InputNumber min={0} precision={0} value={l.bultos} disabled={!editable} style={{ width: 80 }}
          onChange={(v) => cambiar(l.clave, 'bultos', v)} />
      ),
    },
    {
      title: 'Unidades',
      width: 100,
      render: (_, l) => (
        <InputNumber min={0} precision={0} value={l.unidades} disabled={!editable} style={{ width: 80 }}
          onChange={(v) => cambiar(l.clave, 'unidades', v)} />
      ),
    },
    {
      title: 'Total u.',
      align: 'right',
      width: 80,
      render: (_, l) => (cantidad(l) === 0 ? <Typography.Text type="danger">0</Typography.Text> : cantidad(l)),
    },
    {
      title: esDueno && editable ? 'Precio unidad y desc.' : 'Precio unidad',
      align: 'right',
      width: esDueno && editable ? 270 : undefined,
      render: (_, l) => (esDueno && editable
        ? <PrecioEspecial precioLista={l.precioLista} precioManual={l.precioManual} descuento={l.descuento}
            onChange={(m, d) => cambiarPrecio(l.clave, m, d)} />
        : <>{formatearPesos(l.precioUnitario)}{(l.precioManual != null || l.descuento > 0) && <div><Tag color="gold">Precio especial</Tag></div>}</>),
    },
    { title: 'Subtotal', align: 'right', render: (_, l) => formatearPesos(cantidad(l) * l.precioUnitario) },
    {
      width: 90,
      render: (_, l) =>
        editable && (
          <Flex>
            {botonRotura(l)}
            <Button type="text" danger icon={<DeleteOutlined />}
              onClick={() => setLineas((ls) => ls.filter((x) => x.clave !== l.clave))} />
          </Flex>
        ),
    },
  ];

  const detalleDe = (presentacion: string | null, proveedor: string, porBulto: number) =>
    [presentacion, proveedor, `bulto x ${porBulto}`].filter(Boolean).join(' · ');

  // --- Vista de celular: listas en vez de tablas y botones grandes. ---
  const resultadosMovil = (
    <div>
      {resultados.length === 0 && <Typography.Text type="secondary">Ningún producto de la lista coincide</Typography.Text>}
      {resultados.map((i) => (
        <ItemMovil key={i.itemId} titulo={i.nombre}
          detalle={<>{detalleDe(i.presentacion, i.proveedorNombre, i.unidadesPorBulto)}<br />
            u. <b>{formatearPesos(i.precioUnitario)}</b> · bulto {formatearPesos(i.precioBulto)}</>}
          accion={enPedido.has(claveLista(i.itemId)) ? <Tag color="green">Agregado</Tag>
            : i.pedidosCerrados ? <Tag>Cerrado</Tag>
              : <Button type="primary" icon={<PlusOutlined />} onClick={() => agregar(i)} />} />
      ))}
    </div>
  );

  const stockMovil = (
    <div>
      {resultadosStock.map((st) => (
        <ItemMovil key={st.productoId} titulo={st.nombre}
          detalle={<>{detalleDe(st.presentacion, st.proveedorNombre, st.unidadesPorBulto)}<br />
            hay <b>{st.cantidad} u.</b> · u. {formatearPesos(st.precioUnitario)}</>}
          accion={enPedido.has(claveStock(st.productoId)) ? <Tag color="green">Agregado</Tag>
            : <Button type="primary" icon={<PlusOutlined />} onClick={() => agregarStock(st)} />} />
      ))}
    </div>
  );

  const lineasMovil = (
    <div>
      {lineas.map((l) => (
        <ItemMovil key={l.clave} titulo={l.descripcion}
          detalle={detalleDe(l.presentacion, l.proveedorNombre, l.unidadesPorBulto)}
          accion={editable && (
            <Flex>
              {botonRotura(l)}
              <Button type="text" danger icon={<DeleteOutlined />}
                onClick={() => setLineas((ls) => ls.filter((x) => x.clave !== l.clave))} />
            </Flex>
          )}>
          {l.productoStockId != null ? (
            <div style={{ fontSize: 12 }}>
              <Tag color="purple" icon={<InboxOutlined />}>Del depósito</Tag>
              <Typography.Text type={cantidad(l) > maximoStock(l.productoStockId) ? 'danger' : 'secondary'}>
                hay {maximoStock(l.productoStockId)} u.
              </Typography.Text>
            </div>
          ) : (
            <NotaBulto b={bultosConEstePedido.get(l.itemListaId!)} />
          )}
          <Flex gap={8} align="center" wrap style={{ marginTop: 8 }}>
            <InputNumber mode="spinner" min={0} precision={0} inputMode="numeric" value={l.bultos} disabled={!editable}
              prefix="Bultos" style={{ width: 150 }} onChange={(v) => cambiar(l.clave, 'bultos', v)} />
            <InputNumber mode="spinner" min={0} precision={0} inputMode="numeric" value={l.unidades} disabled={!editable}
              prefix="Unid." style={{ width: 150 }} onChange={(v) => cambiar(l.clave, 'unidades', v)} />
          </Flex>
          {esDueno && editable && (
            <Flex justify="start" style={{ marginTop: 8 }}>
              <PrecioEspecial precioLista={l.precioLista} precioManual={l.precioManual} descuento={l.descuento}
                onChange={(m, d) => cambiarPrecio(l.clave, m, d)} />
            </Flex>
          )}
          {!(esDueno && editable) && (l.precioManual != null || l.descuento > 0) && <Tag color="gold" style={{ marginTop: 6 }}>Precio especial</Tag>}
          <Flex justify="space-between" style={{ marginTop: 6 }}>
            <Typography.Text type={cantidad(l) === 0 ? 'danger' : 'secondary'}>
              {cantidad(l)} u. × {formatearPesos(l.precioUnitario)}
            </Typography.Text>
            <Typography.Text strong>{formatearPesos(cantidad(l) * l.precioUnitario)}</Typography.Text>
          </Flex>
        </ItemMovil>
      ))}
    </div>
  );

  if (cargando) {
    return <AppLayout><Spin /></AppLayout>;
  }

  return (
    <AppLayout>
      <Flex vertical gap={16}>
        <Card
          title={pedido ? `Pedido N° ${pedido.id}` : 'Nuevo pedido'}
          extra={
            pedido && (
              <Space wrap>
                <Tag color={ESTADOS_PEDIDO[pedido.estado].color}>{ESTADOS_PEDIDO[pedido.estado].label}</Tag>
                {hasRole('DUENO') && pedido.estado === 'ENTREGADO' && (
                  <Button icon={<FileExcelOutlined />} onClick={() => setHaciendoNota(true)}>
                    {esCelular ? 'N. crédito' : 'Nota de crédito'}
                  </Button>
                )}
                <Button icon={<FileTextOutlined />} onClick={() => window.open(`/pedidos/${pedido.id}/remito`, '_blank')}>
                  Remito
                </Button>
              </Space>
            )
          }
        >
          <Flex gap={12} wrap>
            <Select showSearch optionFilterProp="label" placeholder="Cliente" style={{ width: esCelular ? '100%' : 320 }} value={clienteId}
              onChange={setClienteId} disabled={!editable}
              options={clientes.filter((c) => c.activo || c.id === clienteId).map((c) => ({
                value: c.id,
                label: [c.nombre, c.direccion].filter(Boolean).join(' — '),
              }))} />
            <Input placeholder="Observaciones (opcional)" style={{ flex: 1, minWidth: 240 }} value={observaciones}
              maxLength={500} disabled={!editable} onChange={(e) => setObservaciones(e.target.value)} />
          </Flex>
          {pedido && pedido.faltantes.length > 0 && (
            <Alert type="warning" showIcon style={{ marginTop: 12 }}
              title="El proveedor no entregó todo: se sacó del pedido"
              description={pedido.faltantes.map((f) => `${f.descripcion} × ${f.unidades} u. (−${formatearPesos(f.subtotal)})`).join(' · ')} />
          )}
          {pedido && (pedido.roturas ?? []).length > 0 && (
            <Alert type="error" showIcon style={{ marginTop: 12 }}
              title="Se rompió en el reparto: se sacó del pedido"
              description={(
                <Flex vertical gap={4}>
                  {pedido.roturas.map((r) => (
                    <div key={r.id}>
                      {r.descripcion} × {r.unidades} u. (−{formatearPesos(r.subtotal)}){r.costoTotal != null && ` · pérdida ${formatearPesos(r.costoTotal)}`}
                      <Typography.Text type="secondary"> · {r.motivo}{r.usuarioNombre && ` · ${r.usuarioNombre}`}</Typography.Text>
                      {hasRole('DUENO') && pedido.estado === 'PENDIENTE' && (
                        <Popconfirm title="¿Fue un error? Las unidades vuelven al pedido" okText="Deshacer" cancelText="No"
                          onConfirm={() => deshacer(r.id)}>
                          <Button type="link" size="small">Deshacer</Button>
                        </Popconfirm>
                      )}
                    </div>
                  ))}
                </Flex>
              )} />
          )}
        </Card>

        {editable && (
          <Card size="small" title="Agregar productos de la lista de la semana">
            {semana.length === 0 ? (
              <Alert type="warning" showIcon title="No hay listas vigentes: cargá la lista de la semana primero." />
            ) : (
              <>
                <Input ref={busquedaRef} autoFocus={!esCelular} allowClear size="large" prefix={<SearchOutlined />}
                  placeholder={esCelular ? 'Buscar producto o código' : 'Buscar por nombre, presentación o código (ej: yerba playadito 1kg)'}
                  value={busqueda} onChange={(e) => setBusqueda(e.target.value)} style={{ marginBottom: 8 }} />
                {busqueda.trim().length >= 2 && (esCelular ? resultadosMovil :
                  <Table size="small" columns={columnasResultados} dataSource={resultados} rowKey="itemId"
                    pagination={false} locale={{ emptyText: 'Ningún producto de la lista coincide' }} />
                )}
              </>
            )}
          </Card>
        )}

        {editable && (
          <Card size="small" title={<><InboxOutlined /> Stock del depósito ({deposito.length})</>}
            extra={!esCelular && <Typography.Text type="secondary">Lo que tenemos guardado: se vende hasta agotarlo</Typography.Text>}>
            {deposito.length === 0 ? (
              <Typography.Text type="secondary">No hay nada en el depósito.</Typography.Text>
            ) : (
              <>
                {deposito.length > 5 && (
                  <Input allowClear prefix={<SearchOutlined />} placeholder="Buscar en el depósito"
                    value={busquedaStock} onChange={(e) => setBusquedaStock(e.target.value)} style={{ marginBottom: 8 }} />
                )}
                {esCelular ? stockMovil : (
                  <Table size="small" columns={columnasStock} dataSource={resultadosStock} rowKey="productoId"
                    pagination={{ pageSize: 5, hideOnSinglePage: true }} />
                )}
              </>
            )}
          </Card>
        )}

        <Card
          title={`Productos del pedido (${lineas.length})`}
          extra={!esCelular && <Typography.Title level={4} style={{ margin: 0 }}>Total {formatearPesos(total)}</Typography.Title>}
        >
          {hasRole('DUENO') && pedido?.estado === 'PENDIENTE' && (
            <Flex justify="end" style={{ marginBottom: 12 }}>
              <Popconfirm
                title="¿Recalcular los precios?"
                description={<div style={{ maxWidth: 280 }}>Cada producto toma el precio de hoy, con los márgenes actuales (incluido el especial del cliente). Se guarda recién al tocar &quot;Guardar cambios&quot;; con &quot;Volver&quot; queda como estaba.</div>}
                okText="Recalcular" cancelText="No" onConfirm={recalcular}>
                <Button size="small" icon={<SyncOutlined />} loading={recalculando}>Recalcular precios</Button>
              </Popconfirm>
            </Flex>
          )}
          {lineas.length === 0 ? (
            <Empty description="Buscá productos arriba y agregalos" />
          ) : (
            esCelular ? lineasMovil : <Table size="small" columns={columnasLineas} dataSource={lineas} rowKey="clave" pagination={false} />
          )}
          {editable && !esCelular && (
            <Flex justify="end" gap={8} style={{ marginTop: 16 }}>
              <Button onClick={volver}>Volver</Button>
              <Button type="primary" size="large" loading={guardando} onClick={guardar}>
                {pedidoId ? 'Guardar cambios' : 'Confirmar pedido'}
              </Button>
            </Flex>
          )}
        </Card>

        {editable && (
          <BultosAbiertos filas={[...bultosConEstePedido.values()]} onCompletar={completar}
            titulo="Bultos abiertos de la semana (contando este pedido)" />
        )}

        <Modal open={agregando != null} title={agregando?.descripcion} okText="Agregar al pedido" cancelText="Cancelar"
          onOk={confirmarAgregar} onCancel={() => setAgregando(null)} destroyOnHidden width={420}
          okButtonProps={{ size: 'large', disabled: cantidadAgregando === 0 }} cancelButtonProps={{ size: 'large' }}>
          {agregando && (
            <Flex vertical gap={12}>
              <Typography.Text type="secondary">
                {detalleDe(agregando.presentacion, agregando.proveedorNombre, agregando.unidadesPorBulto)}
                {' · '}u. {formatearPesos(agregando.precioUnitario)}
                {maximoAgregando != null && <> · hay <b>{maximoAgregando} u.</b> en el depósito</>}
              </Typography.Text>
              <Flex gap={12} wrap>
                <Flex vertical gap={4}>
                  <span>Bultos (de {agregando.unidadesPorBulto})</span>
                  <InputNumber autoFocus size="large" min={0} precision={0} inputMode="numeric" placeholder="0" style={{ width: 150 }}
                    value={cantBultos} onChange={setCantBultos} onPressEnter={confirmarAgregar} />
                </Flex>
                <Flex vertical gap={4}>
                  <span>Unidades sueltas</span>
                  <InputNumber size="large" min={0} precision={0} inputMode="numeric" placeholder="0" style={{ width: 150 }}
                    value={cantUnidades} onChange={setCantUnidades} onPressEnter={confirmarAgregar} />
                </Flex>
              </Flex>
              {esDueno && (
                <Flex vertical gap={4}>
                  <span>Precio por unidad y descuento (solo este pedido)</span>
                  <PrecioEspecial size="large" precioLista={agregando.precioLista} precioManual={agregando.precioManual}
                    descuento={agregando.descuento}
                    onChange={(m, d) => setAgregando({ ...agregando, precioManual: m, descuento: d,
                      precioUnitario: precioFinal(agregando.precioLista, m, d) })} />
                </Flex>
              )}
              <Flex justify="space-between">
                <Typography.Text type={maximoAgregando != null && cantidadAgregando > maximoAgregando ? 'danger' : 'secondary'}>
                  {cantidadAgregando} u. × {formatearPesos(agregando.precioUnitario)}
                </Typography.Text>
                <Typography.Text strong>{formatearPesos(cantidadAgregando * agregando.precioUnitario)}</Typography.Text>
              </Flex>
              {agregando.itemListaId != null && cantidadAgregando > 0 && (
                <NotaBulto b={aBultos({
                  ...(bultosConEstePedido.get(agregando.itemListaId) ?? {
                    itemListaId: agregando.itemListaId, productoId: 0, nombre: agregando.descripcion,
                    presentacion: agregando.presentacion, proveedorNombre: agregando.proveedorNombre,
                    unidadesPorBulto: agregando.unidadesPorBulto, unidadesPedidas: 0, bultosCompletos: 0,
                    unidadesSueltas: 0, faltanParaCerrar: 0, cantidadPedidos: 0, pedidosCerrados: false, quienes: [],
                  }),
                  unidadesPedidas: (bultosConEstePedido.get(agregando.itemListaId)?.unidadesPedidas ?? 0) + cantidadAgregando,
                })} />
              )}
            </Flex>
          )}
        </Modal>

        {/* En el celular el total y el botón quedan fijos abajo, siempre a mano. */}
        {editable && esCelular && (
          <>
            <div style={{ height: 64 }} />
            <Flex align="center" gap={8} style={{ position: 'fixed', left: 0, right: 0, bottom: 0, zIndex: 20, padding: '8px 12px',
              background: 'var(--ant-color-bg-container, white)', boxShadow: '0 -2px 8px rgba(0,0,0,0.12)' }}>
              <div style={{ flex: 1 }}>
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>{lineas.length} productos</Typography.Text>
                <div><Typography.Text strong style={{ fontSize: 18 }}>{formatearPesos(total)}</Typography.Text></div>
              </div>
              <Button type="primary" size="large" loading={guardando} onClick={guardar}>
                {pedidoId ? 'Guardar' : 'Confirmar pedido'}
              </Button>
            </Flex>
          </>
        )}
      </Flex>
      {pedido && (
        <RoturaModal pedidoId={pedido.id} linea={rompiendo} onCerrar={() => setRompiendo(null)}
          onRegistrado={(p) => { setRompiendo(null); alCambiarElPedido(p); }} />
      )}
      {pedido && hasRole('DUENO') && pedido.estado === 'ENTREGADO' && (
        <NotaCreditoModal open={haciendoNota} clienteId={pedido.clienteId} clienteNombre={pedido.clienteNombre}
          pedidoId={pedido.id} onCerrar={() => setHaciendoNota(false)}
          onCreada={(nota) => {
            setHaciendoNota(false);
            window.open(`/notas-credito/${nota.id}`, '_blank');
          }} />
      )}
    </AppLayout>
  );
}
