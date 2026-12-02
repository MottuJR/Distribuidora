package com.distribuidora.listas;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Excel original de una lista, tal como lo mandó el proveedor. Está en una tabla aparte para que
 * listar las listas no traiga los archivos.
 */
@Entity
@Table(name = "archivos_lista")
public class ArchivoLista {

    @Id
    @Column(name = "lista_id")
    private Long listaId;

    private String nombre;

    @Column(name = "content_type", length = 150)
    private String contentType;

    @Column(nullable = false)
    private byte[] datos;

    protected ArchivoLista() {
    }

    public ArchivoLista(Long listaId, String nombre, String contentType, byte[] datos) {
        this.listaId = listaId;
        this.nombre = nombre;
        this.contentType = contentType;
        this.datos = datos;
    }

    public Long getListaId() { return listaId; }
    public String getNombre() { return nombre; }
    public String getContentType() { return contentType; }
    public byte[] getDatos() { return datos; }
}
