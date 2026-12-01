package com.distribuidora.listas;

import com.distribuidora.catalogo.FilaLista;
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

/** Una fila de la lista tal como vino del proveedor (sirve también de historial de costos). */
@Entity
@Table(name = "items_lista")
public class ItemLista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lista_id")
    private ListaProveedor lista;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id")
    private Producto producto;

    @Column(nullable = false, length = 200)
    private String descripcion;

    @Column(length = 60)
    private String presentacion;

    @Column(name = "unidades_por_bulto", nullable = false)
    private int unidadesPorBulto;

    @Column(name = "costo_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal costoUnitario;

    @Column(length = 60)
    private String rubro;

    @Column(name = "stock_proveedor", nullable = false)
    private boolean stockProveedor = true;

    protected ItemLista() {
    }

    public ItemLista(ListaProveedor lista, Producto producto, FilaLista fila) {
        this.lista = lista;
        this.producto = producto;
        this.descripcion = fila.descripcion();
        this.presentacion = fila.presentacion();
        this.unidadesPorBulto = fila.unidadesPorBulto();
        this.costoUnitario = fila.costoUnitario();
        this.rubro = fila.rubro();
        this.stockProveedor = fila.stockProveedor();
    }

    public Long getId() { return id; }
    public ListaProveedor getLista() { return lista; }
    public Producto getProducto() { return producto; }
    public String getDescripcion() { return descripcion; }
    public String getPresentacion() { return presentacion; }
    public int getUnidadesPorBulto() { return unidadesPorBulto; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public String getRubro() { return rubro; }
    public boolean isStockProveedor() { return stockProveedor; }
}
