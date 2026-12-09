package com.distribuidora.pedidos;

import com.distribuidora.catalogo.Producto;
import com.distribuidora.core.usuario.Usuario;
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
import java.time.Instant;

/** Lo que se rompió en el reparto: se le sacó al pedido y cuenta como pérdida de mercadería al costo. */
@Entity
@Table(name = "roturas_pedido")
public class RoturaPedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id")
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id")
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_lista_id")
    private ItemLista itemLista;

    @Column(name = "desde_stock", nullable = false)
    private boolean desdeStock;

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

    @Column(nullable = false, length = 300)
    private String motivo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false)
    private Instant fecha = Instant.now();

    protected RoturaPedido() {
    }

    public RoturaPedido(ItemPedido linea, int unidades, String motivo, Usuario usuario) {
        this.pedido = linea.getPedido();
        this.producto = linea.getProducto();
        this.itemLista = linea.getItemLista();
        this.desdeStock = linea.isDesdeStock();
        this.descripcion = linea.getDescripcion();
        this.presentacion = linea.getPresentacion();
        this.unidadesPorBulto = linea.getUnidadesPorBulto();
        this.unidades = unidades;
        this.precioUnitario = linea.getPrecioUnitario();
        this.costoUnitario = linea.getCostoUnitario();
        this.motivo = motivo;
        this.usuario = usuario;
    }

    /** Misma clave que la línea del pedido de donde salió. */
    public String clave() {
        return desdeStock ? "S" + producto.getId() : "L" + itemLista.getId();
    }

    public Long getId() { return id; }
    public Pedido getPedido() { return pedido; }
    public Producto getProducto() { return producto; }
    public ItemLista getItemLista() { return itemLista; }
    public boolean isDesdeStock() { return desdeStock; }
    public String getDescripcion() { return descripcion; }
    public String getPresentacion() { return presentacion; }
    public int getUnidadesPorBulto() { return unidadesPorBulto; }
    public int getUnidades() { return unidades; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public String getMotivo() { return motivo; }
    public Usuario getUsuario() { return usuario; }
    public Instant getFecha() { return fecha; }
}
