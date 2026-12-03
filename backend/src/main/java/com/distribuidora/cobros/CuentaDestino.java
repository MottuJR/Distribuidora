package com.distribuidora.cobros;

import com.distribuidora.core.audit.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Cuenta a la que un cliente puede transferir (de la distribuidora o de un conocido). */
@Entity
@Table(name = "cuentas_destino")
public class CuentaDestino extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(length = 150)
    private String titular;

    @Column(name = "alias_cbu", length = 100)
    private String aliasCbu;

    @Column(nullable = false)
    private boolean activa = true;

    /** De qué socio es (ver módulo socios); null = de la distribuidora. */
    @Column(name = "socio_id")
    private Long socioId;

    protected CuentaDestino() {
    }

    public CuentaDestino(String nombre) {
        this.nombre = nombre;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getTitular() { return titular; }
    public void setTitular(String titular) { this.titular = titular; }
    public String getAliasCbu() { return aliasCbu; }
    public void setAliasCbu(String aliasCbu) { this.aliasCbu = aliasCbu; }
    public boolean isActiva() { return activa; }
    public void setActiva(boolean activa) { this.activa = activa; }
    public Long getSocioId() { return socioId; }
    public void setSocioId(Long socioId) { this.socioId = socioId; }
}
