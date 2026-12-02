package com.distribuidora.pedidos;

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

/** Lo que se le sacó a un pedido porque el mayorista no lo entregó ("no vino"). */
@Entity
@Table(name = "faltantes_pedido")
public class FaltantePedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id")
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_lista_id")
    private ItemLista itemLista;

    @Column(name = "compra_id")
    private Long compraId;

    @Column(nullable = false, length = 200)
    private String descripcion;

    @Column(length = 60)
    private String presentacion;

    @Column(nullable = false)
    private int unidades;

    @Column(name = "precio_unitario", nullable = false, precision = 14, scale = 2)
    private BigDecimal precioUnitario;

    @Column(name = "costo_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal costoUnitario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false)
    private Instant fecha = Instant.now();

    protected FaltantePedido() {
    }

    public FaltantePedido(ItemPedido linea, int unidades, Long compraId, Usuario usuario) {
        this.pedido = linea.getPedido();
        this.itemLista = linea.getItemLista();
        this.compraId = compraId;
        this.descripcion = linea.getDescripcion();
        this.presentacion = linea.getPresentacion();
        this.unidades = unidades;
        this.precioUnitario = linea.getPrecioUnitario();
        this.costoUnitario = linea.getCostoUnitario();
        this.usuario = usuario;
    }

    public void sumar(int mas) {
        this.unidades += mas;
    }

    public Long getId() { return id; }
    public Pedido getPedido() { return pedido; }
    public ItemLista getItemLista() { return itemLista; }
    public Long getCompraId() { return compraId; }
    public String getDescripcion() { return descripcion; }
    public String getPresentacion() { return presentacion; }
    public int getUnidades() { return unidades; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public Usuario getUsuario() { return usuario; }
    public Instant getFecha() { return fecha; }
}
