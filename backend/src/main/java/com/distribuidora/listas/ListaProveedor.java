package com.distribuidora.listas;

import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.proveedores.Proveedor;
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

import java.time.Instant;

@Entity
@Table(name = "listas_proveedor")
public class ListaProveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proveedor_id")
    private Proveedor proveedor;

    @Column(name = "nombre_archivo")
    private String nombreArchivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoLista estado = EstadoLista.VIGENTE;

    @Column(name = "fecha_carga", nullable = false)
    private Instant fechaCarga = Instant.now();

    @Column(name = "fecha_retiro")
    private Instant fechaRetiro;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(name = "pedidos_cerrados", nullable = false)
    private boolean pedidosCerrados;

    @Column(name = "fecha_cierre")
    private Instant fechaCierre;

    protected ListaProveedor() {
    }

    public ListaProveedor(Proveedor proveedor, String nombreArchivo, Usuario usuario) {
        this.proveedor = proveedor;
        this.nombreArchivo = nombreArchivo;
        this.usuario = usuario;
    }

    /** Lista armada a mano para una compra al depósito: no se ofrece a los clientes. */
    public static ListaProveedor paraDeposito(Proveedor proveedor, Usuario usuario) {
        ListaProveedor l = new ListaProveedor(proveedor, "Compra para el depósito", usuario);
        l.estado = EstadoLista.DEPOSITO;
        l.cerrarPedidos();
        return l;
    }

    public void cerrarPedidos() {
        this.pedidosCerrados = true;
        this.fechaCierre = Instant.now();
    }

    public void reabrirPedidos() {
        this.pedidosCerrados = false;
        this.fechaCierre = null;
    }

    public void retirar() {
        this.estado = EstadoLista.RETIRADA;
        this.fechaRetiro = Instant.now();
    }

    public Long getId() { return id; }
    public Proveedor getProveedor() { return proveedor; }
    public String getNombreArchivo() { return nombreArchivo; }
    public EstadoLista getEstado() { return estado; }
    public Instant getFechaCarga() { return fechaCarga; }
    public Instant getFechaRetiro() { return fechaRetiro; }
    public Usuario getUsuario() { return usuario; }
    public boolean isPedidosCerrados() { return pedidosCerrados; }
    public Instant getFechaCierre() { return fechaCierre; }
}
