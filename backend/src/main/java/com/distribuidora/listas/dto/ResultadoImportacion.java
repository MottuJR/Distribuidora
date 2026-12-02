package com.distribuidora.listas.dto;

/** aConfirmar: productos de una lista en PDF a los que falta confirmar bulto y precio (no se venden hasta eso). */
public record ResultadoImportacion(ListaResponse lista, int nuevos, int actualizados, int errores, Long listaRetiradaId,
                                   int aConfirmar) {
}
