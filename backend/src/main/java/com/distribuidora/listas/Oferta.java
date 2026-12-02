package com.distribuidora.listas;

import com.distribuidora.catalogo.PrecioVenta;

/** Un ítem de lista con su precio de venta calculado, para tomar pedidos. */
public record Oferta(ItemLista item, PrecioVenta precio) {

    public boolean vigente() {
        // Un producto nuevo de una lista en PDF no se vende hasta confirmar su bulto y precio.
        return item.getLista().getEstado() == EstadoLista.VIGENTE && !item.isAConfirmar();
    }
}
