import { useEffect, useState } from 'react';
import {
  Alert, Button, Card, Checkbox, Flex, Input, InputNumber, Modal, Popconfirm, Select, Space, Statistic, Table, Tag, Typography, Upload,
  message,
} from 'antd';
import {
  ArrowLeftOutlined, CheckOutlined, EditOutlined, FilePdfOutlined, PlusOutlined, SearchOutlined, UndoOutlined, UploadOutlined,
} from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { Link } from 'react-router-dom';
import {
  actualizarRecepcion, agregarRecibido, cargarRemito, cerrarRecepcion, deshacerRecepcion, devolverFaltante, marcarCobradoSinMandar, reabrirRecepcion, recibirSinProducto, recibirAMano, sacarFaltante, verRemito,
  type CambioRecepcion,
} from '../api/compras';
import { mensajeDeError } from '../api/client';
import { useEsCelular } from '../hooks/useEsCelular';
import { ItemMovil } from './ItemMovil';
import { buscarProductos } from '../api/productos';
import type { Compra, DestinoExtra, ItemCompra, Producto, RemitoSinProducto } from '../types';
import { formatearFecha, formatearPesos, normalizar } from '../utils/formato';

interface Props {
  compra: Compra;
  onCambio: (c: Compra) => void;
}

const comprado = (i: ItemCompra) => i.unidadesCompradas;
/** Más de 0,05 % (la lista trae 4 decimales y el remito 2: no es un cambio de precio). */
const distintos = (a: number, b: number) => Math.abs(a - b) > Math.max(0.01, b * 0.0005);
const precioDistinto = (i: ItemCompra) => i.costoRemito != null && distintos(i.costoRemito, i.costoUnitario);
const conNovedad = (i: ItemCompra) =>
  i.unidadesRecibidas !== comprado(i) || precioDistinto(i) || i.faltaParaClientes > 0 || i.extra > 0 || i.cobradoSinMandar > 0;

/**
 * Recepción de lo que entregó el mayorista: se carga el remito (PDF) o se empieza a mano, se
 * corrige lo que llegó, se saca de los pedidos lo que no vino y se decide qué hacer con lo de más.
 */
export function RecepcionCompra({ compra, onCambio }: Props) {
  const esCelular = useEsCelular();
  const [soloNovedades, setSoloNovedades] = useState(true);
  const [busqueda, setBusqueda] = useState('');
  const [ocupado, setOcupado] = useState(false);
  const [faltaDe, setFaltaDe] = useState<ItemCompra | null>(null);
  const [verSinProducto, setVerSinProducto] = useState(false);
  const [agregarAbierto, setAgregarAbierto] = useState(false);
  const [cobradoDe, setCobradoDe] = useState<ItemCompra | null>(null);
  const [recibiendo, setRecibiendo] = useState<RemitoSinProducto | null>(null);
  const recibida = compra.estado === 'RECIBIDA';
  const editable = compra.estado === 'CONFIRMADA';
  // Lo cobrado y no mandado se marca también con la recepción cerrada, mientras su nota no se haya aplicado.
  const notaAplicada = compra.notaCredito?.compraAplicadaId != null;

  async function hacer(fn: () => Promise<Compra>, ok?: string) {
    setOcupado(true);
    try {
      const c = await fn();
      onCambio(c);
      if (ok) message.success(ok);
      return c;
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo completar la acción'));
      return null;
    } finally {
      setOcupado(false);
    }
  }

  function cambiar(i: ItemCompra, cambio: Partial<CambioRecepcion>) {
    const datos: CambioRecepcion = {
      itemListaId: i.itemListaId,
      unidadesRecibidas: i.unidadesRecibidas ?? 0,
      costoUnitario: i.costoRemito,
      destinoExtra: i.destinoExtra,
      ...cambio,
    };
    void hacer(() => actualizarRecepcion(compra.id, [datos])).then((c) => {
      const nuevo = c?.items.find((x) => x.itemListaId === i.itemListaId);
      if (nuevo && nuevo.cobradoSinMandar !== i.cobradoSinMandar) {
        message.info(nuevo.cobradoSinMandar > 0
          ? `${i.nombre}: como llegó más, "cobrado y no vino" quedó en ${nuevo.cobradoSinMandar} u.`
          : `${i.nombre}: llegó todo lo cobrado, se sacó de la nota de crédito`);
      }
    });
  }

  const subirRemito = (
    <Upload accept=".pdf,application/pdf" showUploadList={false}
      beforeUpload={(f) => {
        void hacer(() => cargarRemito(compra.id, f), 'Remito cargado');
        return false;
      }}>
      <Button type={compra.recepcionIniciada ? 'default' : 'primary'} icon={<UploadOutlined />} loading={ocupado}>
        {compra.recepcionIniciada ? 'Volver a cargar el remito' : 'Cargar remito (PDF)'}
      </Button>
    </Upload>
  );

  if (!compra.recepcionIniciada) {
    if (!editable) return null;
    return (
      <Card title="Recepción de la mercadería">
        <Typography.Paragraph type="secondary">
          Cuando llegue el pedido, cargá el remito del mayorista: se compara con lo comprado y se ve qué no vino, qué vino de
          más y qué cambió de precio. Si no tenés el PDF, empezá a mano (se da por hecho que llegó todo y corregís lo que falte).
        </Typography.Paragraph>
        <Flex gap={8} wrap>
          {subirRemito}
          <Button icon={<EditOutlined />} loading={ocupado} onClick={() => void hacer(() => recibirAMano(compra.id))}>
            Cargar a mano
          </Button>
        </Flex>
      </Card>
    );
  }

  // Al buscar se busca en todos, tengan o no diferencias.
  const texto = normalizar(busqueda.trim());
  const palabras = texto.split(/\s+/).filter(Boolean);
  const filas = palabras.length > 0
    ? compra.items.filter((i) => {
      const nombre = normalizar(`${i.nombre} ${i.presentacion ?? ''} ${i.codigoBarras}`);
      return palabras.every((p) => nombre.includes(p));
    })
    : soloNovedades && !recibida ? compra.items.filter(conNovedad) : compra.items;
  const sinDecidir = compra.items.filter((i) => i.extra > 0 && !i.destinoExtra);
  // Lo cobrado y no mandado ya está explicado (va a la nota de crédito): no cuenta como diferencia.
  const enNota = compra.notaCredito?.total ?? 0;
  const diferenciaTotal = compra.remitoTotal != null && compra.totalRecibido != null
    ? compra.remitoTotal - compra.totalRecibido - enNota : 0;

  const cobrado = (i: ItemCompra) => {
    if (i.unidadesRecibidas == null) return null;
    if (i.cobradoSinMandar > 0) {
      return (
        <Tag color="volcano" style={{ cursor: notaAplicada ? undefined : 'pointer' }}
          title={notaAplicada ? 'La nota ya se aplicó en otra compra' : 'Cambiar'}
          onClick={notaAplicada ? undefined : () => setCobradoDe(i)}>
          Cobrado y no vino: {i.cobradoSinMandar} u.{notaAplicada ? '' : ' ✎'}
        </Tag>
      );
    }
    return notaAplicada ? null : (
      <Button size="small" type="link" style={{ padding: 0 }} onClick={() => setCobradoDe(i)}>Cobrado y no vino</Button>
    );
  };

  const estado = (i: ItemCompra) => (
    <Space size={4} wrap>
      {estadoBase(i)}
      {cobrado(i)}
    </Space>
  );

  const estadoBase = (i: ItemCompra) => {
    if (i.faltaParaClientes > 0) {
      return (
        <Space size={4} wrap>
          <Tag color="red">Faltan {i.faltaParaClientes} u. para clientes</Tag>
          {editable && <Button size="small" danger onClick={() => setFaltaDe(i)}>Sacar de pedidos</Button>}
        </Space>
      );
    }
    if (i.extra > 0) {
      return (
        <Space size={4} wrap>
          <Tag color="gold">Vino {i.extra} u. de más</Tag>
          {editable ? (
            <Select<DestinoExtra> size="small" style={{ width: 130 }} placeholder="¿Qué hago?" value={i.destinoExtra ?? undefined}
              status={i.destinoExtra ? undefined : 'warning'}
              options={[{ label: 'Al depósito', value: 'STOCK' }, { label: 'Se devuelve', value: 'DEVUELTO' }]}
              onChange={(v) => cambiar(i, { destinoExtra: v })} />
          ) : (
            <Tag>{i.destinoExtra === 'DEVUELTO' ? 'Devuelto' : 'Al depósito'}</Tag>
          )}
        </Space>
      );
    }
    if (i.unidadesRecibidas !== comprado(i) && (i.unidadesRecibidas ?? 0) < comprado(i)) {
      return <Tag color="blue">Llegó menos (no afecta a clientes)</Tag>;
    }
    return <Tag color="green">OK</Tag>;
  };

  const llego = (i: ItemCompra) =>
    editable ? (
      <InputNumber key={`${i.itemListaId}-${i.unidadesRecibidas}`} min={0} precision={0} size="small" style={{ width: 80 }}
        defaultValue={i.unidadesRecibidas ?? 0} suffix="u."
        onBlur={(e) => {
          const v = Number(e.target.value);
          if (!Number.isNaN(v) && v >= 0 && v !== i.unidadesRecibidas) cambiar(i, { unidadesRecibidas: v });
        }}
        onPressEnter={(e) => (e.target as HTMLInputElement).blur()} />
    ) : (
      <b>{i.unidadesRecibidas} u.</b>
    );

  const precio = (i: ItemCompra) => {
    const real = i.costoRemito ?? i.costoUnitario;
    const variacion = precioDistinto(i) ? ((real - i.costoUnitario) / i.costoUnitario) * 100 : 0;
    return (
      <Space size={4} wrap>
        {editable ? (
          <InputNumber key={`${i.itemListaId}-${i.costoRemito}`} min={0} size="small" style={{ width: 110 }} prefix="$"
            defaultValue={real} precision={2} decimalSeparator=","
            onBlur={(e) => {
              const v = Number(String(e.target.value).replace(/\./g, '').replace(',', '.'));
              if (!Number.isNaN(v) && v >= 0 && distintos(v, real)) cambiar(i, { costoUnitario: v });
            }}
            onPressEnter={(e) => (e.target as HTMLInputElement).blur()} />
        ) : (
          formatearPesos(real)
        )}
        {variacion !== 0 && (
          <Tag color={variacion > 0 ? 'red' : 'green'} title={`En la lista: ${formatearPesos(i.costoUnitario)}`}>
            {variacion > 0 ? '+' : ''}{variacion.toFixed(1)}%
          </Tag>
        )}
      </Space>
    );
  };

  const columnas: ColumnsType<ItemCompra> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (n: string, i) => (
        <>
          <div>{n}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {[i.presentacion, `bulto x ${i.unidadesPorBulto}`, i.codigoBarras].filter(Boolean).join(' · ')}
          </Typography.Text>
        </>
      ),
    },
    { title: 'Clientes', dataIndex: 'unidadesPedidas', align: 'right', render: (v: number) => `${v} u.` },
    { title: 'Comprado', align: 'right', render: (_, i) => `${comprado(i)} u.` },
    { title: 'Llegó', width: 100, render: (_, i) => llego(i) },
    { title: 'Precio x u. (remito)', width: 190, render: (_, i) => precio(i) },
    { title: '', render: (_, i) => estado(i) },
  ];

  return (
    <Card
      title={recibida ? `Mercadería recibida ${formatearFecha(compra.fechaRecibida)}` : 'Recepción de la mercadería'}
      extra={compra.tieneRemitoPdf && (
        <Button icon={<FilePdfOutlined />} onClick={() => verRemito(compra.id).catch((err) =>
          message.error(mensajeDeError(err, 'No se pudo abrir el remito')))}>
          {esCelular ? 'Remito' : `Ver remito${compra.remitoNumero ? ` N° ${compra.remitoNumero}` : ''}`}
        </Button>
      )}
    >
      <Flex gap={esCelular ? 16 : 40} wrap style={{ marginBottom: 12 }}>
        {compra.remitoTotal != null && <Statistic title="Total del remito" value={formatearPesos(compra.remitoTotal)} />}
        <Statistic title="Total de lo recibido" value={formatearPesos(compra.totalRecibido)} />
        {compra.totalAPagar != null && (compra.notaCredito || compra.notasAplicadas.length > 0) && (
          <Statistic title="A pagar al proveedor" value={formatearPesos(compra.totalAPagar)} />
        )}
        <Statistic title="Estimado al comprar" value={formatearPesos(compra.totalCosto)} />
        {!recibida && (
          <Statistic title="Falta resolver" value={`${compra.pendientes} producto${compra.pendientes === 1 ? '' : 's'}`}
            styles={compra.pendientes ? { content: { color: '#cf1322' } } : undefined} />
        )}
      </Flex>

      {!recibida && Math.abs(diferenciaTotal) >= 1 && (
        <Alert type="info" showIcon style={{ marginBottom: 12 }}
          title={diferenciaTotal > 0
            ? `El remito cobra ${formatearPesos(diferenciaTotal)} más que lo recibido${enNota ? ' (sin contar lo cobrado y no vino)' : ''}`
            : `Lo recibido vale ${formatearPesos(-diferenciaTotal)} más que lo que cobra el remito`}
          description={diferenciaTotal > 0
            ? 'Puede ser lo que vino de más y se devuelve, algo del remito que no está en la lista, o algo que cobró y no mandó y falta marcar con "Cobrado y no vino". Revisalo con el mayorista.'
            : 'Llegó algo que el remito no cobra (cargado con "Agregar algo que llegó") o con otro precio. Revisalo con el mayorista.'} />
      )}
      {compra.sinProducto.length > 0 && (
        <Alert type="warning" showIcon style={{ marginBottom: 12 }}
          title={`${compra.sinProducto.length} renglones del remito no están en la lista del proveedor`}
          description={
            <Flex vertical gap={4}>
              <span>
                No los pedimos (un reemplazo, algo nuevo u otro código).
                {editable && ' Con "Recibir" pasan a la recepción como los demás: al depósito o se devuelven, y si los cobró y no los mandó, a la nota de crédito.'}
              </span>
              {compra.sinProducto.slice(0, verSinProducto ? undefined : 5).map((s) => (
                <Flex key={s.id} gap={8} align="center" wrap>
                  <span>
                    {s.descripcion} — {s.bultos} b. x {s.unidadesPorBulto} u. a {formatearPesos(s.precioUnitario)} ({s.codigos})
                  </span>
                  {editable && <Button size="small" onClick={() => setRecibiendo(s)}>Recibir</Button>}
                </Flex>
              ))}
              {compra.sinProducto.length > 5 && (
                <Button type="link" size="small" style={{ padding: 0, alignSelf: 'flex-start' }}
                  onClick={() => setVerSinProducto((v) => !v)}>
                  {verSinProducto ? 'Ver menos' : `Ver los ${compra.sinProducto.length}`}
                </Button>
              )}
            </Flex>
          } />
      )}

      {recibida && (
        <Flex gap={8} wrap style={{ marginBottom: 12 }}>
          <Popconfirm title="¿Reabrir la recepción?"
            description={<span style={{ display: 'block', maxWidth: 320 }}>
              Sale del depósito lo que entró con esta compra y queda todo lo cargado para que corrijas lo que esté mal.
              Al cerrarla de nuevo, el stock y los costos se recalculan.
            </span>}
            okText="Reabrir" cancelText="Volver"
            onConfirm={() => void hacer(() => reabrirRecepcion(compra.id), 'Recepción reabierta: corregí y cerrala de nuevo')}>
            <Button icon={<EditOutlined />} loading={ocupado}>Reabrir recepción</Button>
          </Popconfirm>
        </Flex>
      )}

      {editable && (
        <Flex gap={8} wrap style={{ marginBottom: 12 }}>
          <Popconfirm title="¿Cerrar la recepción?"
            description="Lo que sobra entra al depósito con el precio del remito. Si después ves un error, se puede reabrir."
            okText="Cerrar" cancelText="Volver" disabled={compra.pendientes > 0}
            onConfirm={() => void hacer(() => cerrarRecepcion(compra.id), 'Mercadería recibida')}>
            <Button type="primary" icon={<CheckOutlined />} disabled={compra.pendientes > 0} loading={ocupado}
              title={compra.pendientes > 0 ? 'Primero resolvé los faltantes y lo que vino de más' : undefined}>
              Cerrar recepción
            </Button>
          </Popconfirm>
          {sinDecidir.length > 1 && (
            <Button loading={ocupado} onClick={() => void hacer(() => actualizarRecepcion(compra.id, sinDecidir.map((i) => ({
              itemListaId: i.itemListaId, unidadesRecibidas: i.unidadesRecibidas ?? 0, costoUnitario: i.costoRemito,
              destinoExtra: 'STOCK' as const,
            }))), 'Lo que vino de más va al depósito')}>
              Todo lo de más al depósito ({sinDecidir.length})
            </Button>
          )}
          <Button icon={<PlusOutlined />} onClick={() => setAgregarAbierto(true)}>Agregar algo que llegó</Button>
          {subirRemito}
          <Popconfirm title="¿Volver atrás?"
            description={compra.faltantes.length > 0
              ? 'Primero devolvé a los pedidos lo que se les sacó por faltantes.'
              : 'Se descarta lo cargado de la recepción (y el remito) y volvés a elegir cómo cargarla.'}
            okText="Volver atrás" cancelText="Cancelar" okButtonProps={{ disabled: compra.faltantes.length > 0 }}
            onConfirm={() => void hacer(() => deshacerRecepcion(compra.id), 'Recepción deshecha')}>
            <Button icon={<ArrowLeftOutlined />} loading={ocupado}>Volver atrás</Button>
          </Popconfirm>
        </Flex>
      )}

      <Flex gap={12} wrap align="center" style={{ marginBottom: 8 }}>
        <Input allowClear prefix={<SearchOutlined />} placeholder="Buscar producto o código" value={busqueda}
          onChange={(e) => setBusqueda(e.target.value)} style={{ width: esCelular ? '100%' : 320 }} />
        {!recibida && (
          <Checkbox checked={soloNovedades} disabled={palabras.length > 0} onChange={(e) => setSoloNovedades(e.target.checked)}>
          Solo los que tienen diferencias ({compra.items.filter(conNovedad).length} de {compra.items.length})
          </Checkbox>
        )}
      </Flex>

      {esCelular ? (
        <div>
          {filas.map((i) => (
            <ItemMovil key={i.itemListaId} titulo={i.nombre}
              detalle={`Clientes ${i.unidadesPedidas} u. · Comprado ${comprado(i)} u.${i.presentacion ? ` · ${i.presentacion}` : ''}`}>
              <Flex vertical gap={6} style={{ marginTop: 6 }}>
                <Flex gap={8} align="center" wrap>
                  <span>Llegó</span>{llego(i)}
                  {precio(i)}
                </Flex>
                <div>{estado(i)}</div>
              </Flex>
            </ItemMovil>
          ))}
          {filas.length === 0 && <Typography.Text type="secondary">{palabras.length ? 'Ningún producto de la compra coincide.' : 'Todo llegó como se compró.'}</Typography.Text>}
        </div>
      ) : (
        <Table size="small" columns={columnas} dataSource={filas} rowKey="itemListaId"
          pagination={{ pageSize: 100, hideOnSinglePage: true }}
          locale={{ emptyText: palabras.length ? 'Ningún producto de la compra coincide' : 'Todo llegó como se compró' }} />
      )}

      {compra.faltantes.length > 0 && (
        <>
          <Typography.Title level={5} style={{ marginTop: 16 }}>Sacado de los pedidos (no vino)</Typography.Title>
          {compra.faltantes.map((f) => (
            <ItemMovil key={f.id}
              titulo={<>{f.descripcion} — {f.unidades} u.</>}
              detalle={<><Link to={`/pedidos/${f.pedidoId}`}>Pedido N° {f.pedidoId}</Link> · {f.clienteNombre} · −{formatearPesos(f.subtotal)}</>}
              accion={editable && (
                <Popconfirm title="¿Devolverlo al pedido?" okText="Devolver" cancelText="Volver"
                  onConfirm={() => void hacer(() => devolverFaltante(compra.id, f.id), 'Devuelto al pedido')}>
                  <Button size="small" icon={<UndoOutlined />}>Deshacer</Button>
                </Popconfirm>
              )} />
          ))}
        </>
      )}

      {editable && (
        <AgregarRecibido compra={compra} abierto={agregarAbierto} ocupado={ocupado} onCerrar={() => setAgregarAbierto(false)}
          onAgregar={async (datos) => {
            const c = await hacer(() => agregarRecibido(compra.id, datos), 'Agregado a lo que llegó');
            if (c) setAgregarAbierto(false);
          }} />
      )}

      {recibiendo && <RecibirRenglon key={recibiendo.id} compra={compra} renglon={recibiendo} ocupado={ocupado}
        onCerrar={() => setRecibiendo(null)}
        onRecibir={async (productoId) => {
          const c = await hacer(() => recibirSinProducto(compra.id, recibiendo.id, productoId), 'Recibido: decidí si va al depósito o se devuelve');
          if (c) setRecibiendo(null);
        }} />}

      {cobradoDe && <CobradoSinMandar key={cobradoDe.itemListaId}
        item={compra.items.find((i) => i.itemListaId === cobradoDe.itemListaId) ?? cobradoDe}
        ocupado={ocupado} onCerrar={() => setCobradoDe(null)}
        onGuardar={async (unidades) => {
          const c = await hacer(() => marcarCobradoSinMandar(compra.id, cobradoDe!.itemListaId, unidades),
            unidades > 0 ? 'Anotado en la nota de crédito del proveedor' : 'Sacado de la nota de crédito');
          if (c) setCobradoDe(null);
        }} />}

      <SacarDePedidos item={faltaDe ? compra.items.find((i) => i.itemListaId === faltaDe.itemListaId) ?? null : null}
        ocupado={ocupado} onCerrar={() => setFaltaDe(null)}
        onSacar={async (pedidoId, unidades) => {
          const c = await hacer(() => sacarFaltante(compra.id, pedidoId, faltaDe!.itemListaId, unidades));
          const it = c?.items.find((i) => i.itemListaId === faltaDe!.itemListaId);
          if (it && it.faltaParaClientes === 0) setFaltaDe(null);
        }} />
    </Card>
  );
}

interface DatosRecibido { productoId: number; bultos: number; unidades: number; costoUnitario: number | null }

/** Algo que llegó y no figura (el remito no lo trae o el sistema no lo leyó): se elige el producto y cuánto vino. */
function AgregarRecibido({ compra, abierto, ocupado, onCerrar, onAgregar }: {
  compra: Compra;
  abierto: boolean;
  ocupado: boolean;
  onCerrar: () => void;
  onAgregar: (datos: DatosRecibido) => Promise<void>;
}) {
  const [productos, setProductos] = useState<Producto[] | null>(null);
  const [datos, setDatos] = useState<Partial<DatosRecibido>>({ bultos: 1, unidades: 0 });

  useEffect(() => {
    if (!abierto || productos) return;
    buscarProductos({ proveedorId: compra.proveedorId }).then(setProductos)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los productos')));
  }, [abierto, productos, compra.proveedorId]);

  const elegido = productos?.find((p) => p.id === datos.productoId);
  const yaEsta = compra.items.find((i) => i.productoId === datos.productoId);
  const unidades = elegido ? (datos.bultos ?? 0) * elegido.unidadesPorBulto + (datos.unidades ?? 0) : 0;

  function cerrar() {
    setDatos({ bultos: 1, unidades: 0 });
    onCerrar();
  }

  return (
    <Modal open={abierto} title="Agregar algo que llegó" onCancel={cerrar} okText="Agregar" cancelText="Cancelar"
      okButtonProps={{ disabled: !elegido || unidades <= 0, loading: ocupado }}
      onOk={() => void onAgregar({ productoId: datos.productoId!, bultos: datos.bultos ?? 0, unidades: datos.unidades ?? 0,
        costoUnitario: datos.costoUnitario ?? null }).then(() => setDatos({ bultos: 1, unidades: 0 }))}>
      <Typography.Paragraph type="secondary">
        Para lo que vino y no figura en la recepción porque el remito no lo trae o no se leyó. Si el producto ya está en la
        lista de abajo, se le suma; si no estaba en la lista (un reemplazo), entra como "vino de más". Si volvés a cargar
        el remito, se borra lo agregado a mano.
      </Typography.Paragraph>
      <Flex vertical gap={12}>
        <Flex vertical gap={4}>
          <span>Producto de {compra.proveedorNombre}</span>
          <Select showSearch allowClear placeholder="Buscar por nombre o código" loading={productos == null}
            value={datos.productoId} style={{ width: '100%' }}
            filterOption={(input, o) => normalizar(String(o?.label ?? '')).includes(normalizar(input))}
            options={(productos ?? []).map((p) => ({
              value: p.id,
              label: `${p.nombre}${p.presentacion ? ` ${p.presentacion}` : ''} · bulto x ${p.unidadesPorBulto} · ${p.codigoBarras}`,
            }))}
            onChange={(v?: number) => setDatos({ bultos: datos.bultos ?? 1, unidades: datos.unidades ?? 0, productoId: v,
              costoUnitario: undefined })} />
          {yaEsta && (
            <Typography.Text type="secondary">
              Ya figura: llegó {yaEsta.unidadesRecibidas ?? 0} u. (comprado {yaEsta.unidadesCompradas} u.). Se le suma lo que pongas.
            </Typography.Text>
          )}
        </Flex>
        <Flex gap={12} wrap>
          <Flex vertical gap={4}>
            <span>Bultos</span>
            <InputNumber min={0} precision={0} value={datos.bultos} style={{ width: 90 }} inputMode="numeric"
              onChange={(v) => setDatos({ ...datos, bultos: v ?? 0 })} />
          </Flex>
          <Flex vertical gap={4}>
            <span>Unidades sueltas</span>
            <InputNumber min={0} precision={0} value={datos.unidades} style={{ width: 110 }} inputMode="numeric"
              onChange={(v) => setDatos({ ...datos, unidades: v ?? 0 })} />
          </Flex>
          <Flex vertical gap={4}>
            <span>Costo por unidad</span>
            <InputNumber min={0.01} precision={2} prefix="$" style={{ width: 140 }} inputMode="decimal"
              value={datos.costoUnitario ?? undefined}
              placeholder={elegido ? String(Math.round(elegido.costoUnitario * 100) / 100) : undefined}
              onChange={(v) => setDatos({ ...datos, costoUnitario: v ?? null })} />
          </Flex>
        </Flex>
        {elegido && (
          <Typography.Text>
            Llegaron <b>{unidades} u.</b>{datos.costoUnitario == null && ' · costo: el de la lista'}
          </Typography.Text>
        )}
      </Flex>
    </Modal>
  );
}

/** El dueño elige a qué pedidos sacarles lo que no vino. */
function SacarDePedidos({ item, ocupado, onCerrar, onSacar }: {
  item: ItemCompra | null;
  ocupado: boolean;
  onCerrar: () => void;
  onSacar: (pedidoId: number, unidades: number) => Promise<void>;
}) {
  const [cantidades, setCantidades] = useState<Map<number, number>>(new Map());
  if (!item) return null;
  return (
    <Modal open title={`Sacar ${item.nombre} de los pedidos`} onCancel={onCerrar} footer={<Button onClick={onCerrar}>Listo</Button>}>
      <Alert type={item.faltaParaClientes > 0 ? 'error' : 'success'} showIcon style={{ marginBottom: 12 }}
        title={item.faltaParaClientes > 0
          ? `Faltan ${item.faltaParaClientes} u.: elegí a qué pedidos sacárselas`
          : 'Listo: lo que llegó alcanza para los pedidos'} />
      {item.pedidos.map((p) => {
        const pendiente = p.estado === 'PENDIENTE';
        const valor = cantidades.get(p.pedidoId) ?? Math.min(item.faltaParaClientes, p.cantidadTotal);
        return (
          <ItemMovil key={p.pedidoId}
            titulo={<>{p.clienteNombre} — {p.cantidadTotal} u.</>}
            detalle={<>Pedido N° {p.pedidoId} · {formatearFecha(p.fecha)}{!pendiente && ` · ${p.estado.toLowerCase()}`}</>}
            accion={pendiente ? (
              <Space size={4}>
                <InputNumber min={1} max={p.cantidadTotal} precision={0} size="small" style={{ width: 70 }} value={valor}
                  onChange={(v) => setCantidades((m) => new Map(m).set(p.pedidoId, v ?? 1))} />
                <Button size="small" danger loading={ocupado} disabled={item.faltaParaClientes === 0 || !valor}
                  onClick={() => void onSacar(p.pedidoId, valor).then(() =>
                    setCantidades((m) => { const n = new Map(m); n.delete(p.pedidoId); return n; }))}>
                  Sacar
                </Button>
              </Space>
            ) : <Tag>No se puede</Tag>} />
        );
      })}
    </Modal>
  );
}

/** Cuántas unidades de un producto cobró el proveedor en el remito y no mandó (van a la nota de crédito). */
function CobradoSinMandar({ item, ocupado, onCerrar, onGuardar }: {
  item: ItemCompra;
  ocupado: boolean;
  onCerrar: () => void;
  onGuardar: (unidades: number) => void;
}) {
  const [unidades, setUnidades] = useState<number | null>(item.cobradoSinMandar || null);
  // Lo que figura como llegado (con lo ya marcado): no se puede marcar más que eso.
  const figura = (item.unidadesRecibidas ?? 0) + item.cobradoSinMandar;
  const precio = item.costoRemito ?? item.costoUnitario;
  return (
    <Modal open title={`Cobrado y no vino — ${item.nombre}`} onCancel={onCerrar} confirmLoading={ocupado}
      okText="Guardar" cancelText="Cancelar" okButtonProps={{ disabled: unidades == null }}
      onOk={() => unidades != null && onGuardar(unidades)}
      footer={(_, { OkBtn, CancelBtn }) => (
        <>
          {item.cobradoSinMandar > 0 && <Button danger loading={ocupado} onClick={() => onGuardar(0)}>Quitar</Button>}
          <CancelBtn />
          <OkBtn />
        </>
      )}>
      <Typography.Paragraph type="secondary">
        Lo que el proveedor te cobró en el remito pero no mandó: se descuenta de lo que llegó (no entra al depósito) y va a
        la nota de crédito de esta compra, que se aplica en la próxima compra a este proveedor. Lo que no vino y tampoco
        te cobraron se corrige en "Llegó".
      </Typography.Paragraph>
      <Flex gap={12} align="center" wrap>
        <InputNumber autoFocus min={1} max={figura} precision={0} value={unidades} onChange={(v) => setUnidades(v)} suffix="u."
          style={{ width: 120 }} />
        <span>× {formatearPesos(precio)} = <b>{formatearPesos(precio * (unidades ?? 0))}</b></span>
      </Flex>
      <Typography.Text type="secondary" style={{ display: 'block', marginTop: 8, fontSize: 12 }}>
        Comprado {item.unidadesCompradas} u. · figura como llegado {figura} u. → llegó {figura - (unidades ?? 0)} u.
        · bulto x {item.unidadesPorBulto}
      </Typography.Text>
    </Modal>
  );
}

/** Recibir un renglón del remito que no está en la lista: es un producto del proveedor o uno nuevo con los datos del remito. */
function RecibirRenglon({ compra, renglon, ocupado, onCerrar, onRecibir }: {
  compra: Compra;
  renglon: RemitoSinProducto;
  ocupado: boolean;
  onCerrar: () => void;
  onRecibir: (productoId: number | null) => void;
}) {
  const [productos, setProductos] = useState<Producto[] | null>(null);
  const [nuevo, setNuevo] = useState(renglon.sugeridoId == null);
  const [productoId, setProductoId] = useState<number | undefined>(renglon.sugeridoId ?? undefined);
  useEffect(() => {
    buscarProductos({ proveedorId: compra.proveedorId }).then(setProductos)
      .catch((err) => message.error(mensajeDeError(err, 'No se pudieron cargar los productos')));
  }, [compra.proveedorId]);
  const unidades = renglon.bultos * renglon.unidadesPorBulto;
  return (
    <Modal open title="Recibir lo que trajo el remito" onCancel={onCerrar} okText="Recibir" cancelText="Cancelar"
      okButtonProps={{ disabled: !nuevo && productoId == null, loading: ocupado }}
      onOk={() => onRecibir(nuevo ? null : productoId!)}>
      <Typography.Paragraph>
        <b>{renglon.descripcion}</b><br />
        {renglon.bultos} b. x {renglon.unidadesPorBulto} u. = {unidades} u. a {formatearPesos(renglon.precioUnitario)} · código {renglon.codigos}
      </Typography.Paragraph>
      <Flex vertical gap={12}>
        <Checkbox checked={!nuevo} onChange={(e) => setNuevo(!e.target.checked)}>Es un producto que ya tenemos de {compra.proveedorNombre}</Checkbox>
        {!nuevo && (
          <Select showSearch placeholder="Buscar por nombre o código" loading={productos == null} value={productoId}
            style={{ width: '100%' }}
            filterOption={(input, o) => normalizar(String(o?.label ?? '')).includes(normalizar(input))}
            options={(productos ?? []).map((p) => ({
              value: p.id,
              label: `${p.nombre}${p.presentacion ? ` ${p.presentacion}` : ''} · bulto x ${p.unidadesPorBulto} · ${p.codigoBarras}`,
            }))}
            onChange={(v: number) => setProductoId(v)} />
        )}
        {nuevo && (
          <Typography.Text type="secondary">
            Se crea el producto con los datos del remito (nombre, código, bulto y costo). Después lo podés revisar en Productos.
          </Typography.Text>
        )}
        {renglon.sugeridoId != null && (
          <Typography.Text type="secondary">Por el código parece ser: {renglon.sugeridoNombre}</Typography.Text>
        )}
        <Typography.Text type="secondary">
          Entra a la recepción con {unidades} u. que no compramos: elegís si van al depósito o se devuelven, y si las cobró y no
          las mandó, las marcás con "Cobrado y no vino". No aparece en la lista de la semana de los clientes.
        </Typography.Text>
      </Flex>
    </Modal>
  );
}
