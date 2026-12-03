package com.distribuidora.pedidos;

import com.distribuidora.catalogo.Producto;
import com.distribuidora.listas.ItemLista;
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

/** Línea de un pedido. Nombre, precio y costo quedan congelados al momento de tomarlo. */
@Entity
@Table(name = "items_pedido")
public class ItemPedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id")
    private Pedido pedido;

    /** null en las líneas que salen del depósito (desdeStock). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_lista_id")
    private ItemLista itemLista;

    @Column(name = "desde_stock", nullable = false)
    private boolean desdeStock;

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
    private int bultos;

    @Column(nullable = false)
    private int unidades;

    @Column(name = "cantidad_total", nullable = false)
    private int cantidadTotal;

    @Column(name = "precio_unitario", nullable = false, precision = 14, scale = 2)
    private BigDecimal precioUnitario;

    @Column(name = "costo_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal costoUnitario;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    protected ItemPedido() {
    }

    public ItemPedido(Pedido pedido, ItemLista itemLista, BigDecimal precioUnitario) {
        this.pedido = pedido;
        this.itemLista = itemLista;
        this.producto = itemLista.getProducto();
        this.descripcion = itemLista.getProducto().getNombre();
        this.presentacion = itemLista.getPresentacion();
        this.unidadesPorBulto = itemLista.getUnidadesPorBulto();
        this.precioUnitario = precioUnitario;
        this.costoUnitario = itemLista.getCostoUnitario();
    }

    /** Línea que sale del depósito propio (no de la lista semanal ni de la compra al proveedor). */
    public ItemPedido(Pedido pedido, Producto producto, String presentacion, int unidadesPorBulto, BigDecimal precioUnitario,
                      BigDecimal costoUnitario) {
        this.pedido = pedido;
        this.producto = producto;
        this.descripcion = producto.getNombre();
        this.presentacion = presentacion;
        this.unidadesPorBulto = unidadesPorBulto;
        this.precioUnitario = precioUnitario;
        this.costoUnitario = costoUnitario;
        this.desdeStock = true;
    }

    /** Clave para comparar líneas: el mismo producto puede venir de la lista y del depósito. */
    public String clave() {
        return desdeStock ? "S" + producto.getId() : "L" + itemLista.getId();
    }

    /** Deja la línea con este total de unidades (en bultos enteros y sueltas). */
    public void setCantidadTotal(int total) {
        setCantidad(total / unidadesPorBulto, total % unidadesPorBulto);
    }

    /** Recalcular precios: la línea toma el precio de hoy (mismo costo, margen actual). */
    public void setPrecioUnitario(BigDecimal precioUnitario) {
        this.precioUnitario = precioUnitario;
        this.subtotal = precioUnitario.multiply(BigDecimal.valueOf(cantidadTotal));
    }

    public void setCostoUnitario(BigDecimal costoUnitario) {
        this.costoUnitario = costoUnitario;
    }

    public void setCantidad(int bultos, int unidades) {
        this.bultos = bultos;
        this.unidades = unidades;
        this.cantidadTotal = bultos * unidadesPorBulto + unidades;
        this.subtotal = precioUnitario.multiply(BigDecimal.valueOf(cantidadTotal));
    }

    public Long getId() { return id; }
    public Pedido getPedido() { return pedido; }
    public ItemLista getItemLista() { return itemLista; }
    public boolean isDesdeStock() { return desdeStock; }
    public Producto getProducto() { return producto; }
    public String getDescripcion() { return descripcion; }
    public String getPresentacion() { return presentacion; }
    public int getUnidadesPorBulto() { return unidadesPorBulto; }
    public int getBultos() { return bultos; }
    public int getUnidades() { return unidades; }
    public int getCantidadTotal() { return cantidadTotal; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
}
