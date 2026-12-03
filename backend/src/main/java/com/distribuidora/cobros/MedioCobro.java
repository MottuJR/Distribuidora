package com.distribuidora.cobros;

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

import com.distribuidora.core.usuario.Usuario;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Una parte de un cobro: efectivo, o una transferencia a una cuenta (con su comprobante). Se puede
 * anular sola (por ejemplo, el cliente transfirió a la cuenta equivocada) sin anular el resto del cobro.
 */
@Entity
@Table(name = "medios_cobro")
public class MedioCobro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cobro_id")
    private Cobro cobro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoMedio tipo;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal monto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cuenta_destino_id")
    private CuentaDestino cuentaDestino;

    /** Solo el id: el archivo se baja aparte, así listar cobros no trae los bytes. */
    @Column(name = "comprobante_id")
    private Long comprobanteId;

    @Column(nullable = false)
    private boolean anulado;

    @Column(name = "motivo_anulacion", length = 300)
    private String motivoAnulacion;

    @Column(name = "fecha_anulacion")
    private Instant fechaAnulacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anulado_por_id")
    private Usuario anuladoPor;

    protected MedioCobro() {
    }

    public MedioCobro(Cobro cobro, TipoMedio tipo, BigDecimal monto, CuentaDestino cuentaDestino) {
        this.cobro = cobro;
        this.tipo = tipo;
        this.monto = monto;
        this.cuentaDestino = cuentaDestino;
    }

    public Long getId() { return id; }
    public Cobro getCobro() { return cobro; }
    public TipoMedio getTipo() { return tipo; }
    public BigDecimal getMonto() { return monto; }
    public CuentaDestino getCuentaDestino() { return cuentaDestino; }
    public Long getComprobanteId() { return comprobanteId; }
    public void setComprobanteId(Long comprobanteId) { this.comprobanteId = comprobanteId; }
    public boolean isAnulado() { return anulado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public Instant getFechaAnulacion() { return fechaAnulacion; }
    public Usuario getAnuladoPor() { return anuladoPor; }

    void anular(String motivo, Usuario usuario) {
        this.anulado = true;
        this.motivoAnulacion = motivo;
        this.fechaAnulacion = Instant.now();
        this.anuladoPor = usuario;
    }
}
