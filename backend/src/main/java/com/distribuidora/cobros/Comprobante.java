package com.distribuidora.cobros;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Archivo del comprobante de una transferencia (imagen o PDF), guardado en la base. */
@Entity
@Table(name = "comprobantes")
public class Comprobante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nombre;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(nullable = false)
    private int tamanio;

    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false)
    private byte[] datos;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Comprobante() {
    }

    public Comprobante(String nombre, String contentType, byte[] datos) {
        this.nombre = nombre;
        this.contentType = contentType;
        this.datos = datos;
        this.tamanio = datos.length;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getContentType() { return contentType; }
    public int getTamanio() { return tamanio; }
    public byte[] getDatos() { return datos; }
}
