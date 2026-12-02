package com.distribuidora.configuracion;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** Parámetros generales del negocio. La tabla tiene una sola fila (id = 1). */
@Entity
@Table(name = "configuracion")
public class Configuracion {

    public static final short ID = 1;

    @Id
    private Short id;

    /** Margen que se aplica a toda la lista si ni el producto ni su categoría tienen uno propio. */
    @Column(name = "margen_general", nullable = false, precision = 6, scale = 2)
    private BigDecimal margenGeneral;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Configuracion() {
    }

    public BigDecimal getMargenGeneral() { return margenGeneral; }

    public void setMargenGeneral(BigDecimal margenGeneral) {
        this.margenGeneral = margenGeneral;
        this.updatedAt = Instant.now();
    }

    public Instant getUpdatedAt() { return updatedAt; }
}
