package com.distribuidora.stock;

import com.distribuidora.catalogo.Producto;
import com.distribuidora.core.usuario.Usuario;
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

/** Cada entrada o salida del depósito. saldo = lo que quedó después del movimiento. */
@Entity
@Table(name = "movimientos_stock")
public class MovimientoStock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id")
    private Producto producto;

    @Column(nullable = false)
    private Instant fecha = Instant.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoMovimientoStock tipo;

    @Column(nullable = false)
    private int cantidad;

    @Column(nullable = false)
    private int saldo;

    @Column(name = "compra_id")
    private Long compraId;

    @Column(name = "pedido_id")
    private Long pedidoId;

    @Column(name = "consumo_id")
    private Long consumoId;

    @Column(length = 300)
    private String motivo;

    /** Solo en los ajustes a mano: qué fue (pérdida, faltante, sobrante...). */
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_ajuste", length = 20)
    private TipoAjusteStock tipoAjuste;

    /** Solo en los ajustes: costo por unidad de ese momento, para valuar pérdidas y sobrantes. */
    @Column(name = "costo_unitario")
    private java.math.BigDecimal costoUnitario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    protected MovimientoStock() {
    }

    MovimientoStock(Producto producto, TipoMovimientoStock tipo, int cantidad, int saldo, Long compraId, Long pedidoId,
                    String motivo, Usuario usuario) {
        this.producto = producto;
        this.tipo = tipo;
        this.cantidad = cantidad;
        this.saldo = saldo;
        this.compraId = compraId;
        this.pedidoId = pedidoId;
        this.motivo = motivo;
        this.usuario = usuario;
    }

    public Long getId() { return id; }
    public Producto getProducto() { return producto; }
    public Instant getFecha() { return fecha; }
    public TipoMovimientoStock getTipo() { return tipo; }
    public int getCantidad() { return cantidad; }
    public int getSaldo() { return saldo; }
    public Long getCompraId() { return compraId; }
    public Long getPedidoId() { return pedidoId; }
    public Long getConsumoId() { return consumoId; }
    public void setConsumoId(Long consumoId) { this.consumoId = consumoId; }
    public TipoAjusteStock getTipoAjuste() { return tipoAjuste; }
    public java.math.BigDecimal getCostoUnitario() { return costoUnitario; }

    void datosDeAjuste(TipoAjusteStock tipoAjuste, java.math.BigDecimal costoUnitario) {
        this.tipoAjuste = tipoAjuste;
        this.costoUnitario = costoUnitario;
    }
    public String getMotivo() { return motivo; }
    public Usuario getUsuario() { return usuario; }
}
