package com.distribuidora.compras;

import com.distribuidora.catalogo.Producto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Un producto que el proveedor cobró y no mandó: unidades al precio del remito. */
@Entity
@Table(name = "items_nota_credito_proveedor")
public class ItemNotaCreditoProveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nota_id")
    private NotaCreditoProveedor nota;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id")
    private Producto producto;

    @Column(nullable = false, length = 200)
    private String descripcion;

    @Column(length = 60)
    private String presentacion;

    @Column(nullable = false)
    private int unidades;

    @Column(name = "precio_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal precioUnitario;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    protected ItemNotaCreditoProveedor() {
    }

    public ItemNotaCreditoProveedor(NotaCreditoProveedor nota, ItemCompra ic) {
        this.nota = nota;
        this.producto = ic.getItemLista().getProducto();
        this.descripcion = producto.getNombre();
        this.presentacion = ic.getItemLista().getPresentacion();
        this.unidades = ic.getCobradoSinMandar();
        this.precioUnitario = ic.costoReal();
        this.subtotal = precioUnitario.multiply(BigDecimal.valueOf(unidades)).setScale(2, RoundingMode.HALF_UP);
    }

    public Long getId() { return id; }
    public Producto getProducto() { return producto; }
    public String getDescripcion() { return descripcion; }
    public String getPresentacion() { return presentacion; }
    public int getUnidades() { return unidades; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
}
