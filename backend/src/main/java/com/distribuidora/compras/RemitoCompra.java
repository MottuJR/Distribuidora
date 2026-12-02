package com.distribuidora.compras;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** El PDF del remito del mayorista, guardado para volver a verlo. */
@Entity
@Table(name = "remitos_compra")
public class RemitoCompra {

    @Id
    @Column(name = "compra_id")
    private Long compraId;

    @Column(length = 255)
    private String nombre;

    @Column(nullable = false)
    private byte[] datos;

    protected RemitoCompra() {
    }

    public RemitoCompra(Long compraId, String nombre, byte[] datos) {
        this.compraId = compraId;
        this.nombre = nombre;
        this.datos = datos;
    }

    public Long getCompraId() { return compraId; }
    public String getNombre() { return nombre; }
    public byte[] getDatos() { return datos; }
}
