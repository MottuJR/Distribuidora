package com.distribuidora.gastos;

import com.distribuidora.cobros.CuentaDestino;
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
import java.time.LocalDate;

/** Un gasto del negocio. No se borra: se anula con motivo (y deja de contar). */
@Entity
@Table(name = "gastos")
public class Gasto extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate fecha;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id")
    private CategoriaGasto categoria;

    @Column(nullable = false, length = 300)
    private String descripcion;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal monto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MedioGasto medio;

    /** Cuenta desde la que se pagó, si fue transferencia (opcional). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cuenta_id")
    private CuentaDestino cuenta;

    /** A quién se le pagó, si es un sueldo o adelanto. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empleado_id")
    private Usuario empleado;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_pago", length = 20)
    private TipoPago tipoPago;

    /** Parte del pago cubierta con consumos descontados (en mano = monto - descuento). */
    @Column(name = "descuento_consumos", nullable = false, precision = 14, scale = 2)
    private BigDecimal descuentoConsumos = BigDecimal.ZERO;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /** Comprobante de la transferencia, si se adjuntó (solo cuando el medio es transferencia). */
    @Column(name = "comprobante_id")
    private Long comprobanteId;

    @Column(nullable = false)
    private boolean anulado;

    @Column(name = "motivo_anulacion", length = 300)
    private String motivoAnulacion;

    protected Gasto() {
    }

    public Gasto(Usuario usuario) {
        this.usuario = usuario;
    }

    public void actualizar(LocalDate fecha, CategoriaGasto categoria, String descripcion, BigDecimal monto, MedioGasto medio,
                           CuentaDestino cuenta) {
        this.fecha = fecha;
        this.categoria = categoria;
        this.descripcion = descripcion;
        this.monto = monto;
        this.medio = medio;
        this.cuenta = medio == MedioGasto.TRANSFERENCIA ? cuenta : null;
        if (medio != MedioGasto.TRANSFERENCIA) this.comprobanteId = null;
    }

    public Long getComprobanteId() { return comprobanteId; }
    public void setComprobanteId(Long comprobanteId) { this.comprobanteId = comprobanteId; }

    public void asignarEmpleado(Usuario empleado, TipoPago tipoPago) {
        this.empleado = empleado;
        this.tipoPago = empleado != null ? tipoPago : null;
    }

    public void setDescuentoConsumos(BigDecimal descuentoConsumos) {
        this.descuentoConsumos = descuentoConsumos;
    }

    public BigDecimal getEnMano() {
        return monto.subtract(descuentoConsumos);
    }

    public void anular(String motivo) {
        this.anulado = true;
        this.motivoAnulacion = motivo;
    }

    public Long getId() { return id; }
    public LocalDate getFecha() { return fecha; }
    public CategoriaGasto getCategoria() { return categoria; }
    public String getDescripcion() { return descripcion; }
    public BigDecimal getMonto() { return monto; }
    public MedioGasto getMedio() { return medio; }
    public CuentaDestino getCuenta() { return cuenta; }
    public Usuario getUsuario() { return usuario; }
    public Usuario getEmpleado() { return empleado; }
    public TipoPago getTipoPago() { return tipoPago; }
    public BigDecimal getDescuentoConsumos() { return descuentoConsumos; }
    public boolean isAnulado() { return anulado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
}
