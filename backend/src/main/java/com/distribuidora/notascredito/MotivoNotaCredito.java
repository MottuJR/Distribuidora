package com.distribuidora.notascredito;

/** Por qué se le hace la nota de crédito al cliente. */
public enum MotivoNotaCredito {
    DEVOLUCION("Devolución"),
    MERCADERIA_DANADA("Mercadería dañada o vencida"),
    DESCUENTO("Descuento o bonificación"),
    ERROR_PRECIO("Error de precio"),
    OTRO("Otro");

    private final String etiqueta;

    MotivoNotaCredito(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() { return etiqueta; }
}
