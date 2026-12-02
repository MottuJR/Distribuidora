package com.distribuidora.empleados;

import com.distribuidora.catalogo.Producto;
import com.distribuidora.core.audit.Auditable;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Lo que un empleado sacó del depósito. El valor queda congelado con el costo y el margen de ese día. */
@Entity
@Table(name = "consumos_empleado")
public class ConsumoEmpleado extends Auditable {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empleado_id")
    private Usuario empleado;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id")
    private Producto producto;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false)
    private int cantidad;

    @Column(name = "costo_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal costoUnitario;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal margen;

    /** Lo que se le cobra: costo × cantidad × (1 + margen). */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal total;

    @Column(name = "total_costo", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalCosto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoConsumo estado = EstadoConsumo.PENDIENTE;

    /** El pago (gasto) en que se descontó. */
    @Column(name = "gasto_id")
    private Long gastoId;

    @Column(name = "resuelto_el")
    private LocalDate resueltoEl;

    @Column(length = 300)
    private String motivo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resuelto_por_id")
    private Usuario resueltoPor;

    protected ConsumoEmpleado() {
    }

    public ConsumoEmpleado(Usuario empleado, Producto producto, LocalDate fecha, int cantidad, BigDecimal costoUnitario,
                           BigDecimal margen, Usuario usuario) {
        this.empleado = empleado;
        this.producto = producto;
        this.fecha = fecha;
        this.cantidad = cantidad;
        this.costoUnitario = costoUnitario;
        this.margen = margen;
        this.usuario = usuario;
        this.totalCosto = costoUnitario.multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP);
        this.total = costoUnitario.multiply(BigDecimal.valueOf(cantidad))
                .multiply(CIEN.add(margen)).divide(CIEN, 2, RoundingMode.HALF_UP);
    }

    public void descontar(Long gastoId, LocalDate el, Usuario por) {
        resolver(EstadoConsumo.DESCONTADO, el, por, null);
        this.gastoId = gastoId;
    }

    public void bonificar(LocalDate el, Usuario por, String motivo) {
        resolver(EstadoConsumo.BONIFICADO, el, por, motivo);
    }

    public void anular(LocalDate el, Usuario por, String motivo) {
        resolver(EstadoConsumo.ANULADO, el, por, motivo);
    }

    /** El pago en que se descontó se anuló: vuelve a deberse. */
    public void volverAPendiente() {
        this.estado = EstadoConsumo.PENDIENTE;
        this.gastoId = null;
        this.resueltoEl = null;
        this.resueltoPor = null;
    }

    private void resolver(EstadoConsumo estado, LocalDate el, Usuario por, String motivo) {
        this.estado = estado;
        this.resueltoEl = el;
        this.resueltoPor = por;
        this.motivo = motivo;
    }

    public Long getId() { return id; }
    public Usuario getEmpleado() { return empleado; }
    public Producto getProducto() { return producto; }
    public LocalDate getFecha() { return fecha; }
    public int getCantidad() { return cantidad; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public BigDecimal getMargen() { return margen; }
    public BigDecimal getTotal() { return total; }
    public BigDecimal getTotalCosto() { return totalCosto; }
    public EstadoConsumo getEstado() { return estado; }
    public Long getGastoId() { return gastoId; }
    public LocalDate getResueltoEl() { return resueltoEl; }
    public String getMotivo() { return motivo; }
    public Usuario getUsuario() { return usuario; }
    public Usuario getResueltoPor() { return resueltoPor; }
}
