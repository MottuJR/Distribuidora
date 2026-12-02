package com.distribuidora.gastos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "categorias_gasto")
public class CategoriaGasto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100, unique = true)
    private String nombre;

    @Column(nullable = false)
    private boolean activa = true;

    /** Pide a qué empleado se le pagó (sueldos y adelantos). */
    @Column(name = "es_sueldo", nullable = false)
    private boolean esSueldo;

    protected CategoriaGasto() {
    }

    public CategoriaGasto(String nombre) {
        this.nombre = nombre;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public boolean isActiva() { return activa; }
    public boolean isEsSueldo() { return esSueldo; }
    public void setEsSueldo(boolean esSueldo) { this.esSueldo = esSueldo; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public void setActiva(boolean activa) { this.activa = activa; }
}
