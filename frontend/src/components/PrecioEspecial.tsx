import { Flex, InputNumber, Typography } from 'antd';
import { formatearPesos } from '../utils/formato';
import { precioFinal } from '../utils/precio';

interface Props {
  precioLista: number;
  precioManual: number | null;
  descuento: number;
  /** Precio igual al de lista = sin precio propio. */
  onChange: (precioManual: number | null, descuento: number) => void;
  disabled?: boolean;
  size?: 'small' | 'middle' | 'large';
}

/**
 * Solo el dueño, al tomar o editar un pedido: precio por unidad propio y/o descuento en %, solo para ese pedido.
 * Debajo se ve el precio de lista cuando se cambió.
 */
export function PrecioEspecial({ precioLista, precioManual, descuento, onChange, disabled, size }: Props) {
  const especial = precioManual != null || descuento > 0;
  return (
    <Flex vertical gap={2} align="end">
      <Flex gap={4} wrap justify="end">
        <InputNumber size={size} min={0.01} precision={2} prefix="$" inputMode="decimal" disabled={disabled}
          aria-label="Precio por unidad" style={{ width: 140 }} value={precioManual ?? precioLista}
          onChange={(v) => onChange(v == null || v === precioLista ? null : v, descuento)} />
        <InputNumber size={size} min={0} max={99.9} precision={1} suffix="%" inputMode="decimal" disabled={disabled}
          aria-label="Descuento" placeholder="0" style={{ width: 96 }} value={descuento || null}
          onChange={(v) => onChange(precioManual, v ?? 0)} />
      </Flex>
      {especial && (
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          lista <Typography.Text delete type="secondary">{formatearPesos(precioLista)}</Typography.Text>
          {' → '}<b>{formatearPesos(precioFinal(precioLista, precioManual, descuento))}</b>
        </Typography.Text>
      )}
    </Flex>
  );
}
