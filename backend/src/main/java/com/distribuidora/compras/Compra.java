package com.distribuidora.compras;

import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.listas.ListaProveedor;
import com.distribuidora.proveedores.Proveedor;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Compra al proveedor, armada al cerrar la toma de pedidos de su lista de la semana. */
@Entity
@Table(name = "compras")
public class Compra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proveedor_id")
    private Proveedor proveedor;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lista_id")
    private ListaProveedor lista;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCompra estado = EstadoCompra.BORRADOR;

    @Column(nullable = false)
    private Instant fecha = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(name = "fecha_confirmada")
    private Instant fechaConfirmada;

    @Column(name = "fecha_recibida")
    private Instant fechaRecibida;

    @Column(name = "remito_numero", length = 50)
    private String remitoNumero;

    @Column(name = "remito_total", precision = 14, scale = 2)
    private java.math.BigDecimal remitoTotal;

    @OneToMany(mappedBy = "compra", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ItemCompra> items = new ArrayList<>();

    protected Compra() {
    }

    public Compra(ListaProveedor lista, Usuario usuario) {
        this.lista = lista;
        this.proveedor = lista.getProveedor();
        this.usuario = usuario;
    }

    public void recibir() {
        this.estado = EstadoCompra.RECIBIDA;
        this.fechaRecibida = Instant.now();
    }

    /** Se reabre la recepción para corregirla: vuelve a confirmada, con lo cargado tal cual. */
    public void reabrirRecepcion() {
        this.estado = EstadoCompra.CONFIRMADA;
        this.fechaRecibida = null;
    }

    public void datosRemito(String numero, java.math.BigDecimal total) {
        this.remitoNumero = numero;
        this.remitoTotal = total;
    }

    public void confirmar() {
        this.estado = EstadoCompra.CONFIRMADA;
        this.fechaConfirmada = Instant.now();
    }

    public Long getId() { return id; }
    public Proveedor getProveedor() { return proveedor; }
    public ListaProveedor getLista() { return lista; }
    public EstadoCompra getEstado() { return estado; }
    public Instant getFecha() { return fecha; }
    public Usuario getUsuario() { return usuario; }
    public Instant getFechaConfirmada() { return fechaConfirmada; }
    public Instant getFechaRecibida() { return fechaRecibida; }
    public String getRemitoNumero() { return remitoNumero; }
    public java.math.BigDecimal getRemitoTotal() { return remitoTotal; }
    public List<ItemCompra> getItems() { return items; }
}
