/** Precio que se cobra: el propio (o el de lista) menos el descuento, redondeado al centavo como en el backend. */
export function precioFinal(precioLista: number, precioManual: number | null, descuento: number) {
  return Math.round((precioManual ?? precioLista) * (100 - descuento)) / 100;
}
