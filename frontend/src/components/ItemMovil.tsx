import type { ReactNode } from 'react';
import { Flex, Typography } from 'antd';

interface Props {
  titulo: ReactNode;
  detalle?: ReactNode;
  /** Botón o dato a la derecha (ej. "Agregar", el total). */
  accion?: ReactNode;
  children?: ReactNode;
  onClick?: () => void;
}

/** Renglón para listas en el celular, en lugar de una fila de tabla. */
export function ItemMovil({ titulo, detalle, accion, children, onClick }: Props) {
  return (
    <div onClick={onClick} style={{ padding: '10px 4px', borderBottom: '1px solid var(--ant-color-border-secondary, #f0f0f0)', cursor: onClick ? 'pointer' : undefined }}>
      <Flex gap={8} align="center" justify="space-between">
        <div style={{ minWidth: 0, flex: 1 }}>
          <Typography.Text strong>{titulo}</Typography.Text>
          {detalle && <div><Typography.Text type="secondary" style={{ fontSize: 13 }}>{detalle}</Typography.Text></div>}
        </div>
        {accion && <div style={{ flexShrink: 0 }}>{accion}</div>}
      </Flex>
      {children}
    </div>
  );
}
