package com.distribuidora.stock;

import com.distribuidora.catalogo.Producto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** Lo que hay en el depósito propio de un producto (en unidades), con el costo de lo último que entró. */
@Entity
@Table(name = "stock")
public class Stock {

    @Id
    @Column(name = "producto_id")
    private Long productoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id", insertable = false, updatable = false)
    private Producto producto;

    @Column(nullable = false)
    private int cantidad;

    @Column(name = "costo_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal costoUnitario;

    @Column(name = "unidades_por_bulto", nullable = false)
    private int unidadesPorBulto;

    @Column(length = 60)
    private String presentacion;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Stock() {
    }

    Stock(Producto producto, BigDecimal costoUnitario, int unidadesPorBulto, String presentacion) {
        this.productoId = producto.getId();
        this.producto = producto;
        actualizarDatos(costoUnitario, unidadesPorBulto, presentacion);
    }

    void actualizarDatos(BigDecimal costoUnitario, int unidadesPorBulto, String presentacion) {
        this.costoUnitario = costoUnitario;
        this.unidadesPorBulto = Math.max(1, unidadesPorBulto);
        this.presentacion = presentacion;
    }

    /** Suma (o resta, con delta negativo) unidades. Nunca queda negativo. */
    void mover(int delta) {
        if (cantidad + delta < 0) {
            throw new IllegalStateException("Stock negativo");
        }
        cantidad += delta;
        updatedAt = Instant.now();
    }

    public Long getProductoId() { return productoId; }
    public Producto getProducto() { return producto; }
    public int getCantidad() { return cantidad; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public int getUnidadesPorBulto() { return unidadesPorBulto; }
    public String getPresentacion() { return presentacion; }
    public Instant getUpdatedAt() { return updatedAt; }
}
