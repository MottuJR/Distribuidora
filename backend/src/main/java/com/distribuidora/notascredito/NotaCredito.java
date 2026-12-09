package com.distribuidora.notascredito;

import com.distribuidora.clientes.Cliente;
import com.distribuidora.core.usuario.Usuario;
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
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Nota de crédito a un cliente: le baja la cuenta corriente y descuenta de lo vendido. Puede llevar productos de un
 * pedido entregado (cada uno vuelve al depósito o se pierde) y/o un monto libre. No se borra: se anula.
 */
@Entity
@Table(name = "notas_credito")
public class NotaCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    @Column(name = "pedido_id")
    private Long pedidoId;

    @Column(nullable = false)
    private Instant fecha = Instant.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MotivoNotaCredito motivo;

    @Column(length = 300)
    private String detalle;

    @Column(name = "monto_libre", nullable = false, precision = 14, scale = 2)
    private BigDecimal montoLibre = BigDecimal.ZERO;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false)
    private boolean anulada;

    @Column(name = "motivo_anulacion", length = 300)
    private String motivoAnulacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anulada_por")
    private Usuario anuladaPor;

    @OneToMany(mappedBy = "nota", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ItemNotaCredito> items = new ArrayList<>();

    protected NotaCredito() {
    }

    public NotaCredito(Cliente cliente, Long pedidoId, MotivoNotaCredito motivo, String detalle, BigDecimal montoLibre,
                       Usuario usuario) {
        this.cliente = cliente;
        this.pedidoId = pedidoId;
        this.motivo = motivo;
        this.detalle = detalle;
        this.montoLibre = montoLibre;
        this.usuario = usuario;
    }

    public void agregar(ItemNotaCredito item) {
        items.add(item);
    }

    public void calcularTotal() {
        this.total = items.stream().map(ItemNotaCredito::getSubtotal).reduce(montoLibre, BigDecimal::add);
    }

    public void anular(String motivo, Usuario por) {
        this.anulada = true;
        this.motivoAnulacion = motivo;
        this.anuladaPor = por;
    }

    public Long getId() { return id; }
    public Cliente getCliente() { return cliente; }
    public Long getPedidoId() { return pedidoId; }
    public Instant getFecha() { return fecha; }
    public MotivoNotaCredito getMotivo() { return motivo; }
    public String getDetalle() { return detalle; }
    public BigDecimal getMontoLibre() { return montoLibre; }
    public BigDecimal getTotal() { return total; }
    public Usuario getUsuario() { return usuario; }
    public boolean isAnulada() { return anulada; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public Usuario getAnuladaPor() { return anuladaPor; }
    public List<ItemNotaCredito> getItems() { return items; }
}
