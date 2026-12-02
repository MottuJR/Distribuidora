import type { BultoConsolidado } from '../types';

/** Recalcula bultos completos / sueltas / faltantes a partir de las unidades pedidas. */
export function aBultos(base: Omit<BultoConsolidado, 'bultosCompletos' | 'unidadesSueltas' | 'faltanParaCerrar'>): BultoConsolidado {
  const sueltas = base.unidadesPedidas % base.unidadesPorBulto;
  return {
    ...base,
    bultosCompletos: Math.floor(base.unidadesPedidas / base.unidadesPorBulto),
    unidadesSueltas: sueltas,
    faltanParaCerrar: sueltas === 0 ? 0 : base.unidadesPorBulto - sueltas,
  };
}
