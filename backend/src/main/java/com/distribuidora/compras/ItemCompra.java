package com.distribuidora.compras;

import com.distribuidora.listas.ItemLista;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Bultos a comprar de un producto. Lo pedido por los clientes se calcula al vuelo. */
@Entity
@Table(name = "items_compra")
public class ItemCompra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "compra_id")
    private Compra compra;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_lista_id")
    private ItemLista itemLista;

    @Column(nullable = false)
    private int bultos;

    /** Además de los bultos, unidades sueltas (proveedores que venden por unidad). */
    @Column(name = "unidades_sueltas", nullable = false)
    private int unidadesSueltas;

    /** Lo que llegó (null = todavía no se recibió). */
    @Column(name = "unidades_recibidas")
    private Integer unidadesRecibidas;

    /** Precio por unidad del remito del mayorista (null = el de la lista). */
    @Column(name = "costo_remito", precision = 14, scale = 4)
    private java.math.BigDecimal costoRemito;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "destino_extra", length = 20)
    private DestinoExtra destinoExtra;

    /** Lo que el proveedor cobró en el remito y no mandó (lo marca el dueño): va a la nota de crédito. */
    @Column(name = "cobrado_sin_mandar", nullable = false)
    private int cobradoSinMandar;

    protected ItemCompra() {
    }

    public ItemCompra(Compra compra, ItemLista itemLista, int bultos) {
        this.compra = compra;
        this.itemLista = itemLista;
        this.bultos = bultos;
    }

    public Long getId() { return id; }
    public Compra getCompra() { return compra; }
    public ItemLista getItemLista() { return itemLista; }
    public int getBultos() { return bultos; }
    public void setBultos(int bultos) { this.bultos = bultos; }
    public int getUnidadesSueltas() { return unidadesSueltas; }
    public void setUnidadesSueltas(int unidadesSueltas) { this.unidadesSueltas = unidadesSueltas; }

    /** Lo que se le compra al proveedor, en unidades. */
    public long unidadesCompradas() {
        return (long) bultos * itemLista.getUnidadesPorBulto() + unidadesSueltas;
    }
    public Integer getUnidadesRecibidas() { return unidadesRecibidas; }
    public void setUnidadesRecibidas(Integer unidadesRecibidas) { this.unidadesRecibidas = unidadesRecibidas; }
    public java.math.BigDecimal getCostoRemito() { return costoRemito; }
    public void setCostoRemito(java.math.BigDecimal costoRemito) { this.costoRemito = costoRemito; }
    public DestinoExtra getDestinoExtra() { return destinoExtra; }
    public int getCobradoSinMandar() { return cobradoSinMandar; }
    public void setCobradoSinMandar(int cobradoSinMandar) { this.cobradoSinMandar = cobradoSinMandar; }
    public void setDestinoExtra(DestinoExtra destinoExtra) { this.destinoExtra = destinoExtra; }

    /** Costo real por unidad: el del remito si se cargó, si no el de la lista. */
    public java.math.BigDecimal costoReal() {
        return costoRemito != null ? costoRemito : itemLista.getCostoUnitario();
    }
}
