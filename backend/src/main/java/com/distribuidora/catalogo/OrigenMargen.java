package com.distribuidora.catalogo;

/** De dónde salió el margen que se aplicó al precio de venta. */
public enum OrigenMargen {
    /** Margen especial del cliente para ese proveedor (pisa a todos los demás). */
    CLIENTE,
    PRODUCTO,
    CATEGORIA,
    /** Margen propio del proveedor (reemplaza al general). */
    PROVEEDOR,
    GENERAL
}
