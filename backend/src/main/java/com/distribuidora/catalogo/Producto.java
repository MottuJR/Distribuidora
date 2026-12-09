package com.distribuidora.catalogo;

import com.distribuidora.core.audit.Auditable;
import com.distribuidora.proveedores.Proveedor;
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

/**
 * Producto del catálogo histórico: uno por (proveedor, código de barras). Queda guardado aunque
 * deje de venir en las listas, así la próxima vez que aparezca ya tiene nuestro nombre y categoría.
 */
@Entity
@Table(name = "productos")
public class Producto extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proveedor_id")
    private Proveedor proveedor;

    @Column(name = "codigo_barras", nullable = false, length = 30)
    private String codigoBarras;

    /** Nuestro nombre (editable). Arranca igual al del proveedor. */
    @Column(nullable = false, length = 200)
    private String nombre;

    /** Nombre tal como vino en la última lista del proveedor. */
    @Column(name = "nombre_proveedor", nullable = false, length = 200)
    private String nombreProveedor;

    @Column(length = 60)
    private String presentacion;

    @Column(name = "unidades_por_bulto", nullable = false)
    private int unidadesPorBulto;

    /** Costo por unidad de la última lista. */
    @Column(name = "costo_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal costoUnitario;

    /** Hoja de la lista del proveedor donde vino la última vez (ALMACEN, BEBIDAS, ...). */
    @Column(length = 60)
    private String rubro;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    /** Margen propio del producto; si es null se usa el de la categoría o el general. */
    @Column(name = "margen_porcentaje", precision = 6, scale = 2)
    private BigDecimal margenPorcentaje;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_revision", nullable = false, length = 20)
    private EstadoRevision estadoRevision = EstadoRevision.A_REVISAR;

    @Column(nullable = false)
    private boolean activo = true;

    /** Listas en PDF: si el precio que manda el proveedor es por caja (true) o por unidad (false); null = no se confirmó. */
    @Column(name = "precio_por_bulto")
    private Boolean precioPorBulto;

    protected Producto() {
    }

    public Producto(Proveedor proveedor, String codigoBarras, String nombreProveedor, String presentacion,
                    int unidadesPorBulto, BigDecimal costoUnitario) {
        this.proveedor = proveedor;
        this.codigoBarras = codigoBarras;
        this.nombre = nombreProveedor;
        this.nombreProveedor = nombreProveedor;
        this.presentacion = presentacion;
        this.unidadesPorBulto = unidadesPorBulto;
        this.costoUnitario = costoUnitario;
    }

    public Long getId() { return id; }
    public Proveedor getProveedor() { return proveedor; }
    public String getCodigoBarras() { return codigoBarras; }
    public void setCodigoBarras(String codigoBarras) { this.codigoBarras = codigoBarras; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getNombreProveedor() { return nombreProveedor; }
    public void setNombreProveedor(String nombreProveedor) { this.nombreProveedor = nombreProveedor; }
    public String getPresentacion() { return presentacion; }
    public void setPresentacion(String presentacion) { this.presentacion = presentacion; }
    public int getUnidadesPorBulto() { return unidadesPorBulto; }
    public void setUnidadesPorBulto(int unidadesPorBulto) { this.unidadesPorBulto = unidadesPorBulto; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public Boolean getPrecioPorBulto() { return precioPorBulto; }
    public void setPrecioPorBulto(Boolean precioPorBulto) { this.precioPorBulto = precioPorBulto; }
    public String getRubro() { return rubro; }
    public void setRubro(String rubro) { this.rubro = rubro; }
    public Categoria getCategoria() { return categoria; }
    public void setCategoria(Categoria categoria) { this.categoria = categoria; }
    public BigDecimal getMargenPorcentaje() { return margenPorcentaje; }
    public void setMargenPorcentaje(BigDecimal margenPorcentaje) { this.margenPorcentaje = margenPorcentaje; }
    public EstadoRevision getEstadoRevision() { return estadoRevision; }
    public void setEstadoRevision(EstadoRevision estadoRevision) { this.estadoRevision = estadoRevision; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
