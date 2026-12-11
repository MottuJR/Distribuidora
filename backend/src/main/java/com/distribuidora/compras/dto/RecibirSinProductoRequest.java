package com.distribuidora.compras.dto;

/** Recibir un renglón del remito que no está en la lista: productoId de un producto del proveedor, o null para crearlo con los datos del remito. */
public record RecibirSinProductoRequest(Long productoId) {
}
