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
}
