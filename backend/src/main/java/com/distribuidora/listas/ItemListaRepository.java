package com.distribuidora.listas;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ItemListaRepository extends JpaRepository<ItemLista, Long> {

    @Query("select i from ItemLista i join fetch i.producto p left join fetch p.categoria where i.lista.id = :listaId")
    List<ItemLista> findByListaId(Long listaId);

    @Query("""
            select i from ItemLista i
            join fetch i.lista l join fetch l.proveedor
            join fetch i.producto p left join fetch p.categoria
            where l.estado = com.distribuidora.listas.EstadoLista.VIGENTE
            """)
    List<ItemLista> findVigentes();

    @Query("""
            select i from ItemLista i
            join fetch i.lista l join fetch l.proveedor
            join fetch i.producto p left join fetch p.categoria
            where i.id in :ids
            """)
    List<ItemLista> findConListaYProducto(java.util.Collection<Long> ids);

    @Query("""
            select i from ItemLista i
            join fetch i.lista l join fetch l.proveedor
            join fetch i.producto p left join fetch p.categoria
            where l.estado = com.distribuidora.listas.EstadoLista.VIGENTE and p.id in :productoIds
            """)
    List<ItemLista> findVigentesDeProductos(java.util.Collection<Long> productoIds);

    @Query("select i from ItemLista i join fetch i.lista l where i.producto.id = :productoId order by l.fechaCarga desc")
    List<ItemLista> findHistorialDeProducto(Long productoId);

    @Query("select i.lista.id, count(i), sum(case when i.aConfirmar = true then 1 else 0 end) from ItemLista i group by i.lista.id")
    List<Object[]> contarPorLista();

    @Query(value = "select exists (select 1 from items_pedido where item_lista_id = :itemId)", nativeQuery = true)
    boolean tienePedidos(Long itemId);
}
