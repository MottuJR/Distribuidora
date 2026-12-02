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

import java.math.BigDecimal;

/** Una parte de un cobro: efectivo, o una transferencia a una cuenta (con su comprobante). */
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
}
