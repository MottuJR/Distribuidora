package com.distribuidora.compras;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** Un renglón del remito que no está en la lista del proveedor. */
@Entity
@Table(name = "remito_sin_producto")
public class RemitoSinProducto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "compra_id", nullable = false)
    private Long compraId;

    @Column(nullable = false, length = 200)
    private String codigos;

    @Column(nullable = false, length = 300)
    private String descripcion;

    @Column(name = "unidades_por_bulto", nullable = false)
    private int unidadesPorBulto;

    @Column(nullable = false)
    private int bultos;

    @Column(name = "precio_unitario", nullable = false, precision = 14, scale = 4)
    private BigDecimal precioUnitario;

    protected RemitoSinProducto() {
    }

    public RemitoSinProducto(Long compraId, String codigos, String descripcion, int unidadesPorBulto, int bultos,
                             BigDecimal precioUnitario) {
        this.compraId = compraId;
        this.codigos = codigos.length() > 200 ? codigos.substring(0, 200) : codigos;
        this.descripcion = descripcion.length() > 300 ? descripcion.substring(0, 300) : descripcion;
        this.unidadesPorBulto = unidadesPorBulto;
        this.bultos = bultos;
        this.precioUnitario = precioUnitario;
    }

    public Long getId() { return id; }
    public Long getCompraId() { return compraId; }
    public String getCodigos() { return codigos; }
    public String getDescripcion() { return descripcion; }
    public int getUnidadesPorBulto() { return unidadesPorBulto; }
    public int getBultos() { return bultos; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
}
