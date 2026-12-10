package com.distribuidora.compras;

import com.distribuidora.proveedores.Proveedor;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Nota de crédito a favor de la distribuidora: lo que el proveedor cobró en el remito de una compra y no mandó.
 * Una por compra; se rearma cada vez que el dueño cambia lo marcado. Se aplica en otra compra al mismo proveedor.
 */
@Entity
@Table(name = "notas_credito_proveedor")
public class NotaCreditoProveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proveedor_id")
    private Proveedor proveedor;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "compra_id")
    private Compra compra;

    @Column(nullable = false)
    private Instant fecha = Instant.now();

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "compra_aplicada_id")
    private Compra compraAplicada;

    @Column(name = "aplicada_el")
    private Instant aplicadaEl;

    @OneToMany(mappedBy = "nota", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("descripcion")
    private List<ItemNotaCreditoProveedor> items = new ArrayList<>();

    protected NotaCreditoProveedor() {
    }

    public NotaCreditoProveedor(Compra compra) {
        this.compra = compra;
        this.proveedor = compra.getProveedor();
    }

    public void recalcularTotal() {
        this.total = items.stream().map(ItemNotaCreditoProveedor::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void aplicarEn(Compra destino) {
        this.compraAplicada = destino;
        this.aplicadaEl = destino == null ? null : Instant.now();
    }

    public Long getId() { return id; }
    public Proveedor getProveedor() { return proveedor; }
    public Compra getCompra() { return compra; }
    public Instant getFecha() { return fecha; }
    public BigDecimal getTotal() { return total; }
    public Compra getCompraAplicada() { return compraAplicada; }
    public Instant getAplicadaEl() { return aplicadaEl; }
    public List<ItemNotaCreditoProveedor> getItems() { return items; }
}
