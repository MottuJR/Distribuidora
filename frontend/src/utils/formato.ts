const pesos = new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS' });

export function formatearPesos(valor: number | null | undefined): string {
  return valor == null ? '—' : pesos.format(valor);
}

export function formatearFecha(iso: string | null | undefined): string {
  return iso ? new Date(iso).toLocaleString('es-AR', { dateStyle: 'short', timeStyle: 'short' }) : '—';
}

/** Comparación de texto sin mayúsculas ni acentos, para los buscadores. */
export function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
}
