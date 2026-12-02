package com.distribuidora.listas;

import com.distribuidora.catalogo.PrecioVenta;

/** Un ítem de lista con su precio de venta calculado, para tomar pedidos. */
public record Oferta(ItemLista item, PrecioVenta precio) {

    public boolean vigente() {
        return item.getLista().getEstado() == EstadoLista.VIGENTE;
    }
}
