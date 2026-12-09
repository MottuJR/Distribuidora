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

    /** Listas en PDF: el precio tal como vino (por unidad o por caja). */
    @Column(name = "precio_lista", precision = 14, scale = 4)
    private BigDecimal precioLista;

    @Column(name = "precio_por_bulto")
    private Boolean precioPorBulto;

    /** Producto nuevo de una lista en PDF: falta confirmar unidades por bulto y si el precio es por caja. No se vende hasta confirmarlo. */
    @Column(name = "a_confirmar", nullable = false)
    private boolean aConfirmar;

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
    }

    /** Compra para el depósito: el costo por unidad que se carga a mano. */
    public void cambiarCosto(BigDecimal costoUnitario) {
        this.costoUnitario = costoUnitario;
    }

    public Long getId() { return id; }
    public ListaProveedor getLista() { return lista; }
    public Producto getProducto() { return producto; }
    public String getDescripcion() { return descripcion; }
    public String getPresentacion() { return presentacion; }
    public int getUnidadesPorBulto() { return unidadesPorBulto; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public String getRubro() { return rubro; }
    public BigDecimal getPrecioLista() { return precioLista; }
    public Boolean getPrecioPorBulto() { return precioPorBulto; }
    public boolean isAConfirmar() { return aConfirmar; }

    /** Para listas en PDF: el precio original y cómo se interpreta. */
    public void formato(BigDecimal precioLista, boolean precioPorBulto, boolean aConfirmar) {
        this.precioLista = precioLista;
        this.precioPorBulto = precioPorBulto;
        this.aConfirmar = aConfirmar;
    }

    /** Se confirma (o corrige) cuántas unidades trae la caja y si el precio es por caja: recalcula el costo por unidad. */
    public void confirmarFormato(int unidadesPorBulto, boolean precioPorBulto) {
        this.unidadesPorBulto = unidadesPorBulto;
        this.precioPorBulto = precioPorBulto;
        this.costoUnitario = costoPorUnidad(precioLista, unidadesPorBulto, precioPorBulto);
        this.aConfirmar = false;
    }

    public static BigDecimal costoPorUnidad(BigDecimal precio, int unidadesPorBulto, boolean precioPorBulto) {
        return precioPorBulto && unidadesPorBulto > 1
                ? precio.divide(BigDecimal.valueOf(unidadesPorBulto), 4, java.math.RoundingMode.HALF_UP)
                : precio.setScale(4, java.math.RoundingMode.HALF_UP);
    }
}
