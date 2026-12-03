package com.distribuidora.socios;

import com.distribuidora.core.audit.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Socio de la distribuidora: recibe transferencias de clientes en sus cuentas y/o le presta plata
 * al negocio. Lleva saldo (nos debe / le debemos), salvo los dueños.
 */
@Entity
@Table(name = "socios")
public class Socio extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(length = 50)
    private String telefono;

    @Column(length = 500)
    private String notas;

    /** Los dueños no llevan saldo: lo que entra a sus cuentas es del negocio. */
    @Column(name = "es_dueno", nullable = false)
    private boolean esDueno;

    @Column(nullable = false)
    private boolean activo = true;

    protected Socio() {
    }

    public Socio(String nombre) {
        this.nombre = nombre;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getNotas() { return notas; }
    public void setNotas(String notas) { this.notas = notas; }
    public boolean isEsDueno() { return esDueno; }
    public void setEsDueno(boolean esDueno) { this.esDueno = esDueno; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
