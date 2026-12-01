package com.distribuidora.listas.dto;

public record ResultadoImportacion(ListaResponse lista, int nuevos, int actualizados, int errores, Long listaRetiradaId) {
}
