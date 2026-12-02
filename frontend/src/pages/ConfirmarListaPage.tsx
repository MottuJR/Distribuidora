import { useEffect, useMemo, useState } from 'react';
import {
  Alert, Button, Card, Checkbox, Flex, Input, InputNumber, Popconfirm, Segmented, Select, Spin, Table, Tag, Typography, message,
} from 'antd';
import { CheckOutlined, SearchOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { Link, useParams } from 'react-router-dom';
import { AppLayout } from '../layout/AppLayout';
import { confirmarFormato, itemsDeLista, listarListas, type FormatoItem } from '../api/listas';
import { mensajeDeError } from '../api/client';
import { useEsCelular } from '../hooks/useEsCelular';
import { ItemMovil } from '../components/ItemMovil';
import type { ItemLista, ListaProveedor } from '../types';
import { formatearFecha, formatearPesos, normalizar } from '../utils/formato';

type Formato = { unidadesPorBulto: number; precioPorBulto: boolean };

/**
 * Listas en PDF (Baggio): por cada producto nuevo, cuántas unidades trae la caja y si el precio de
 * la lista es por caja o por unidad. Se confirma una vez y queda guardado para las semanas siguientes.
 */
export function ConfirmarListaPage() {
  const { id } = useParams();
  const listaId = Number(id);
  const esCelular = useEsCelular();
  const [lista, setLista] = useState<ListaProveedor | null>(null);
  const [items, setItems] = useState<ItemLista[] | null>(null);
  const [cambios, setCambios] = useState<Map<number, Formato>>(new Map());
  const [soloAConfirmar, setSoloAConfirmar] = useState(true);
  const [busqueda, setBusqueda] = useState('');
  const [rubro, setRubro] = useState<string>();
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    listarListas().then((ls) => setLista(ls.find((l) => l.id === listaId) ?? null)).catch(() => undefined);
    itemsDeLista(listaId).then(setItems).catch((err) => message.error(mensajeDeError(err, 'No se pudo cargar la lista')));
  }, [listaId]);

  const deLaLista = useMemo(() => (items ?? []).filter((i) => i.precioLista != null), [items]);
  const pendientes = deLaLista.filter((i) => i.aConfirmar).length;
  const rubros = useMemo(() => [...new Set(deLaLista.map((i) => i.rubro).filter(Boolean))] as string[], [deLaLista]);

  const palabras = normalizar(busqueda.trim()).split(/\s+/).filter(Boolean);
  const filas = deLaLista.filter((i) =>
    (!soloAConfirmar || i.aConfirmar || cambios.has(i.itemId))
    && (!rubro || i.rubro === rubro)
    && palabras.every((p) => normalizar(`${i.nombre} ${i.codigoBarras}`).includes(p)));

  const formato = (i: ItemLista): Formato =>
    cambios.get(i.itemId) ?? { unidadesPorBulto: i.unidadesPorBulto, precioPorBulto: !!i.precioPorBulto };
  const cambiar = (i: ItemLista, c: Partial<Formato>) =>
    setCambios((m) => new Map(m).set(i.itemId, { ...formato(i), ...c }));
  const costoUnidad = (i: ItemLista) => {
    const f = formato(i);
    return f.precioPorBulto && f.unidadesPorBulto > 1 ? i.precioLista! / f.unidadesPorBulto : i.precioLista!;
  };

  // Se guarda lo que se tocó y se confirma lo que falta confirmar de lo que se ve.
  const aGuardar = useMemo(() => {
    const ids = new Set<number>([...cambios.keys()]);
    for (const i of filas) if (i.aConfirmar) ids.add(i.itemId);
    return deLaLista.filter((i) => ids.has(i.itemId));
  }, [cambios, filas, deLaLista]);

  async function guardar() {
    setGuardando(true);
    try {
      const datos: FormatoItem[] = aGuardar.map((i) => ({ itemId: i.itemId, ...formato(i) }));
      setItems(await confirmarFormato(listaId, datos));
      setCambios(new Map());
      message.success(`${datos.length} productos confirmados`);
    } catch (err) {
      message.error(mensajeDeError(err, 'No se pudo guardar'));
    } finally {
      setGuardando(false);
    }
  }

  if (!items) return <AppLayout><Spin /></AppLayout>;

  const unidades = (i: ItemLista) => (
    <InputNumber min={1} max={1000} precision={0} size="small" style={{ width: 80 }} value={formato(i).unidadesPorBulto}
      onChange={(v) => cambiar(i, { unidadesPorBulto: v ?? 1 })} />
  );
  const precioEs = (i: ItemLista) => (
    <Segmented size="small" value={formato(i).precioPorBulto ? 'caja' : 'unidad'}
      options={[{ label: 'Por unidad', value: 'unidad' }, { label: 'Por caja', value: 'caja' }]}
      onChange={(v) => cambiar(i, { precioPorBulto: v === 'caja' })} />
  );
  const resultado = (i: ItemLista) => {
    const u = costoUnidad(i);
    return (
      <span>
        <b>{formatearPesos(u)}</b> c/u
        {formato(i).unidadesPorBulto > 1 && (
          <Typography.Text type="secondary"> · caja {formatearPesos(u * formato(i).unidadesPorBulto)}</Typography.Text>
        )}
      </span>
    );
  };
  const estado = (i: ItemLista) =>
    i.aConfirmar ? <Tag color="orange">A confirmar</Tag> : cambios.has(i.itemId) ? <Tag color="blue">Cambiado</Tag> : <Tag color="green">Confirmado</Tag>;

  const columnas: ColumnsType<ItemLista> = [
    {
      title: 'Producto',
      dataIndex: 'nombre',
      render: (n: string, i) => (
        <>
          <div>{n}</div>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>{[i.codigoBarras, i.rubro].filter(Boolean).join(' · ')}</Typography.Text>
        </>
      ),
    },
    { title: 'Precio en la lista', align: 'right', render: (_, i) => formatearPesos(i.precioLista) },
    { title: 'U. por caja', width: 100, render: (_, i) => unidades(i) },
    { title: 'El precio es', width: 190, render: (_, i) => precioEs(i) },
    { title: 'Costo', render: (_, i) => resultado(i) },
    { title: '', width: 110, render: (_, i) => estado(i) },
  ];

  return (
    <AppLayout>
      <Flex vertical gap={16}>
        <Card title={lista ? `Confirmar lista de ${lista.proveedorNombre} — ${formatearFecha(lista.fechaCarga)}` : 'Confirmar lista'}
          extra={<Link to="/listas">Volver a listas</Link>}>
          <Typography.Paragraph type="secondary">
            Esta lista no dice cuántas unidades trae cada caja, y el precio a veces es por unidad y a veces por caja. El sistema lo
            adivinó desde la descripción: revisalo una vez y queda guardado. Las próximas semanas solo vas a revisar los productos
            nuevos. Los productos a confirmar <b>no se ofrecen a los clientes</b> hasta confirmarlos.
          </Typography.Paragraph>
          {pendientes === 0 ? (
            <Alert type="success" showIcon title="Todos los productos están confirmados" />
          ) : (
            <Alert type="warning" showIcon title={`Faltan confirmar ${pendientes} de ${deLaLista.length} productos`} />
          )}
          {deLaLista.length === 0 && (
            <Alert type="info" showIcon style={{ marginTop: 8 }} title="Esta lista se cargó desde Excel: no hace falta confirmar nada." />
          )}
        </Card>

        <Card>
          <Flex gap={12} wrap align="center" style={{ marginBottom: 12 }}>
            <Input allowClear prefix={<SearchOutlined />} placeholder="Buscar producto o código" value={busqueda}
              onChange={(e) => setBusqueda(e.target.value)} style={{ width: esCelular ? '100%' : 280 }} />
            <Select allowClear placeholder="Rubro" value={rubro} onChange={setRubro} style={{ width: esCelular ? '100%' : 220 }}
              options={rubros.map((r) => ({ value: r, label: r }))} />
            <Checkbox checked={soloAConfirmar} onChange={(e) => setSoloAConfirmar(e.target.checked)}>Solo los que faltan confirmar</Checkbox>
          </Flex>
          <Flex gap={8} wrap style={{ marginBottom: 12 }}>
            <Popconfirm title={`¿Guardar ${aGuardar.length} productos?`}
              description="Los que faltaban confirmar pasan a venderse con lo que se ve en pantalla."
              okText="Guardar" cancelText="Volver" disabled={aGuardar.length === 0} onConfirm={guardar}>
              <Button type="primary" icon={<CheckOutlined />} loading={guardando} disabled={aGuardar.length === 0}>
                Confirmar los que se ven ({aGuardar.length})
              </Button>
            </Popconfirm>
            {cambios.size > 0 && <Button onClick={() => setCambios(new Map())}>Deshacer cambios</Button>}
          </Flex>

          {esCelular ? (
            <div>
              {filas.map((i) => (
                <ItemMovil key={i.itemId} titulo={i.nombre}
                  detalle={`${i.codigoBarras} · en la lista ${formatearPesos(i.precioLista)}`} accion={estado(i)}>
                  <Flex vertical gap={6} style={{ marginTop: 6 }}>
                    <Flex gap={8} align="center" wrap><span>U. por caja</span>{unidades(i)}{precioEs(i)}</Flex>
                    <div>{resultado(i)}</div>
                  </Flex>
                </ItemMovil>
              ))}
              {filas.length === 0 && <Typography.Text type="secondary">No hay productos para mostrar.</Typography.Text>}
            </div>
          ) : (
            <Table size="small" columns={columnas} dataSource={filas} rowKey="itemId"
              pagination={{ pageSize: 50, showSizeChanger: false, hideOnSinglePage: true }}
              locale={{ emptyText: 'No hay productos para mostrar' }} />
          )}
        </Card>
      </Flex>
    </AppLayout>
  );
}
