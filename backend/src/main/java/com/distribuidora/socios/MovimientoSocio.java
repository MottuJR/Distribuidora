package com.distribuidora.socios;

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

/** Préstamo, devolución, entrega de lo cobrado o gasto pagado por un socio. No se borra: se anula. */
@Entity
@Table(name = "movimientos_socio")
public class MovimientoSocio extends Auditable {

    /** Efectivo o transferencia (solo informativo). */
    public enum Medio { EFECTIVO, TRANSFERENCIA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "socio_id")
    private Socio socio;

    @Column(nullable = false)
    private LocalDate fecha;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoMovimientoSocio tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Medio medio;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal monto;

    @Column(length = 300)
    private String detalle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false)
    private boolean anulado;

    @Column(name = "motivo_anulacion", length = 300)
    private String motivoAnulacion;

    @Column(name = "comprobante_id")
    private Long comprobanteId;

    protected MovimientoSocio() {
    }

    public MovimientoSocio(Socio socio, LocalDate fecha, TipoMovimientoSocio tipo, Medio medio, BigDecimal monto,
                           String detalle, Usuario usuario) {
        this.socio = socio;
        this.fecha = fecha;
        this.tipo = tipo;
        this.medio = medio;
        this.monto = monto;
        this.detalle = detalle;
        this.usuario = usuario;
    }

    public void anular(String motivo) {
        this.anulado = true;
        this.motivoAnulacion = motivo;
    }

    public Long getId() { return id; }
    public Socio getSocio() { return socio; }
    public LocalDate getFecha() { return fecha; }
    public TipoMovimientoSocio getTipo() { return tipo; }
    public Medio getMedio() { return medio; }
    public BigDecimal getMonto() { return monto; }
    public String getDetalle() { return detalle; }
    public Usuario getUsuario() { return usuario; }
    public boolean isAnulado() { return anulado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public Long getComprobanteId() { return comprobanteId; }
    public void setComprobanteId(Long comprobanteId) { this.comprobanteId = comprobanteId; }
}
