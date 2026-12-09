package com.distribuidora.notascredito;

import com.distribuidora.catalogo.Producto;
import com.distribuidora.pedidos.ItemPedido;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** Un producto devuelto en la nota de crédito, al precio con que se le vendió. */
@Entity
@Table(name = "items_nota_credito")
public class ItemNotaCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nota_id")
    private NotaCredito nota;

    /** La de la línea del pedido ("L" + item de lista o "S" + producto del depósito). */
    @Column(nullable = false, length = 30)
    private String clave;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id")
    private Producto producto;

    @Column(nullable = false, length = 200)
    private String descripcion;

    @Column(length = 60)
    private String presentacion;

    @Column(name = "unidades_por_bulto", nullable = false)
    private int unidadesPorBulto;

    @Column(nullable = false)
    private int unidades;

    @Column(name = "precio_unitario", nullable = false, precision = 14, scale = 2)
    private BigDecimal precioUnitario;

    @Column(name = "costo_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal costoUnitario;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DestinoDevolucion destino;

    protected ItemNotaCredito() {
    }

    public ItemNotaCredito(NotaCredito nota, ItemPedido linea, int unidades, DestinoDevolucion destino) {
        this.nota = nota;
        this.clave = linea.clave();
        this.producto = linea.getProducto();
        this.descripcion = linea.getDescripcion();
        this.presentacion = linea.getPresentacion();
        this.unidadesPorBulto = linea.getUnidadesPorBulto();
        this.unidades = unidades;
        this.precioUnitario = linea.getPrecioUnitario();
        this.costoUnitario = linea.getCostoUnitario();
        this.subtotal = linea.getPrecioUnitario().multiply(BigDecimal.valueOf(unidades));
        this.destino = destino;
    }

    public Long getId() { return id; }
    public NotaCredito getNota() { return nota; }
    public String getClave() { return clave; }
    public Producto getProducto() { return producto; }
    public String getDescripcion() { return descripcion; }
    public String getPresentacion() { return presentacion; }
    public int getUnidadesPorBulto() { return unidadesPorBulto; }
    public int getUnidades() { return unidades; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
    public DestinoDevolucion getDestino() { return destino; }
}
