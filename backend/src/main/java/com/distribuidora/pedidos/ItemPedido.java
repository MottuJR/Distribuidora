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

    /** El que se cobra: (precioManual o precioLista) menos el descuento. */
    @Column(name = "precio_unitario", nullable = false, precision = 14, scale = 2)
    private BigDecimal precioUnitario;

    /** El que calculó el sistema (costo + margen) al tomarlo o al recalcular. */
    @Column(name = "precio_lista", nullable = false, precision = 14, scale = 2)
    private BigDecimal precioLista;

    /** El que puso el dueño solo para este pedido; null = el de lista. */
    @Column(name = "precio_manual", precision = 14, scale = 2)
    private BigDecimal precioManual;

    @Column(name = "descuento_porcentaje", nullable = false, precision = 5, scale = 2)
    private BigDecimal descuentoPorcentaje = BigDecimal.ZERO;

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
        this.precioLista = precioUnitario;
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
        this.precioLista = precioUnitario;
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

    /**
     * Recalcular precios: el precio de lista pasa a ser el de hoy (mismo costo, margen actual). Si el dueño le
     * puso un precio propio lo conserva; el descuento se aplica sobre el nuevo.
     */
    /**
     * Se corrigió cuántas unidades trae el bulto (o si el precio era por caja) del producto de la lista: se
     * mantienen los bultos y las sueltas que pidió el cliente y se recalculan las unidades y el costo.
     */
    public void corregirFormato(int unidadesPorBulto, BigDecimal costoUnitario) {
        this.unidadesPorBulto = Math.max(1, unidadesPorBulto);
        this.costoUnitario = costoUnitario;
        setCantidad(bultos, unidades);
    }

    public void setPrecioLista(BigDecimal precioLista) {
        this.precioLista = precioLista;
        recalcularPrecio();
    }

    /** Solo el dueño: precio propio para este pedido (null = el de lista) y descuento en % (0 = sin descuento). */
    public void aplicarPrecioEspecial(BigDecimal precioManual, BigDecimal descuentoPorcentaje) {
        this.precioManual = precioManual;
        this.descuentoPorcentaje = descuentoPorcentaje == null ? BigDecimal.ZERO : descuentoPorcentaje;
        recalcularPrecio();
    }

    private void recalcularPrecio() {
        BigDecimal base = precioManual != null ? precioManual : precioLista;
        this.precioUnitario = base.multiply(BigDecimal.valueOf(100).subtract(descuentoPorcentaje))
                .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
        this.subtotal = precioUnitario.multiply(BigDecimal.valueOf(cantidadTotal));
    }

    /** ¿El dueño le cambió el precio o le hizo descuento? */
    public boolean tienePrecioEspecial() {
        return precioManual != null || descuentoPorcentaje.signum() > 0;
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
    public BigDecimal getPrecioLista() { return precioLista; }
    public BigDecimal getPrecioManual() { return precioManual; }
    public BigDecimal getDescuentoPorcentaje() { return descuentoPorcentaje; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
}
