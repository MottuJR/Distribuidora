package com.distribuidora.clientes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** Margen especial de un cliente para todo lo de un proveedor: pisa el del producto, la categoría y el general. */
@Entity
@Table(name = "margenes_cliente")
public class MargenCliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "proveedor_id", nullable = false)
    private Long proveedorId;

    @Column(name = "margen_porcentaje", nullable = false)
    private BigDecimal margenPorcentaje;

    protected MargenCliente() {
    }

    public MargenCliente(Long clienteId, Long proveedorId, BigDecimal margenPorcentaje) {
        this.clienteId = clienteId;
        this.proveedorId = proveedorId;
        this.margenPorcentaje = margenPorcentaje;
    }

    public Long getId() { return id; }
    public Long getClienteId() { return clienteId; }
    public Long getProveedorId() { return proveedorId; }
    public BigDecimal getMargenPorcentaje() { return margenPorcentaje; }
}
