package com.distribuidora.proveedores;

import com.distribuidora.core.audit.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "proveedores")
public class Proveedor extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(length = 150)
    private String contacto;

    @Column(length = 30)
    private String telefono;

    @Column(length = 160)
    private String email;

    @Column(nullable = false)
    private boolean activo = true;

    /** Vende por unidad, no solo bulto cerrado: la compra se arma con unidades sueltas. */
    @Column(name = "vende_suelto", nullable = false)
    private boolean vendeSuelto;

    /** Margen propio (%): reemplaza al general para sus productos. Null = usa el general. */
    @Column(name = "margen_porcentaje", precision = 6, scale = 2)
    private java.math.BigDecimal margenPorcentaje;

    protected Proveedor() {
    }

    public Proveedor(String nombre) {
        this.nombre = nombre;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getContacto() { return contacto; }
    public void setContacto(String contacto) { this.contacto = contacto; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public boolean isVendeSuelto() { return vendeSuelto; }
    public void setVendeSuelto(boolean vendeSuelto) { this.vendeSuelto = vendeSuelto; }
    public java.math.BigDecimal getMargenPorcentaje() { return margenPorcentaje; }
    public void setMargenPorcentaje(java.math.BigDecimal margenPorcentaje) { this.margenPorcentaje = margenPorcentaje; }
}
