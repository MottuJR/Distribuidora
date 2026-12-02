/** "2 bultos + 5 u." / "1 bulto" / "7 u." */
export function formatearCantidad(bultos: number, unidades: number): string {
  const partes: string[] = [];
  if (bultos > 0) partes.push(`${bultos} ${bultos === 1 ? 'bulto' : 'bultos'}`);
  if (unidades > 0) partes.push(`${unidades} u.`);
  return partes.join(' + ') || '0';
}
