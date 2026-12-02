package com.distribuidora.pedidos;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    @Query("""
            select p from Pedido p join fetch p.cliente join fetch p.vendedor
            where (:clienteId is null or p.cliente.id = :clienteId)
              and (:vendedorId is null or p.vendedor.id = :vendedorId)
              and (:estado is null or p.estado = :estado)
              and p.fecha >= :desde and p.fecha < :hasta
            order by p.fecha desc
            """)
    List<Pedido> buscar(@Param("clienteId") Long clienteId, @Param("vendedorId") Long vendedorId,
                        @Param("estado") EstadoPedido estado, @Param("desde") Instant desde,
                        @Param("hasta") Instant hasta);

    @Query("select p from Pedido p join fetch p.cliente join fetch p.vendedor left join fetch p.items where p.id = :id")
    Optional<Pedido> findConItems(@Param("id") Long id);

    @Query("""
            select new com.distribuidora.pedidos.dto.LineaDeItem(i.itemLista.id, p.id, c.nombre, i.cantidadTotal, p.estado, p.fecha)
            from ItemPedido i join i.pedido p join p.cliente c
            where i.itemLista.id in :ids and p.estado <> com.distribuidora.pedidos.EstadoPedido.CANCELADO
            order by p.id
            """)
    List<com.distribuidora.pedidos.dto.LineaDeItem> lineasDeItems(@Param("ids") java.util.Collection<Long> ids);

    /** Unidades pedidas por ítem de las listas vigentes (sin cancelados), y en cuántos pedidos. */
    @Query("""
            select i.itemLista.id, sum(i.cantidadTotal), count(distinct i.pedido.id) from ItemPedido i
            where i.pedido.estado <> com.distribuidora.pedidos.EstadoPedido.CANCELADO
              and i.itemLista.lista.estado = com.distribuidora.listas.EstadoLista.VIGENTE
            group by i.itemLista.id
            """)
    List<Object[]> unidadesPedidasDeLaSemana();

    @Query("select p.cliente.id, sum(p.total) from Pedido p where p.estado = com.distribuidora.pedidos.EstadoPedido.ENTREGADO group by p.cliente.id")
    List<Object[]> totalEntregadoPorCliente();

    @Query("select p from Pedido p join fetch p.vendedor where p.cliente.id = :clienteId and p.estado = com.distribuidora.pedidos.EstadoPedido.ENTREGADO")
    List<Pedido> entregadosDeCliente(@Param("clienteId") Long clienteId);

    /** Por pedido: cantidad de líneas y costo total (costo congelado × unidades). */
    @Query("select p.id, count(i), sum(i.costoUnitario * i.cantidadTotal) from Pedido p join p.items i where p.id in :ids group by p.id")
    List<Object[]> resumirItems(@Param("ids") List<Long> ids);

    /** Costo real (el del remito) en las líneas de un ítem de lista, en los pedidos no cancelados. */
    @org.springframework.data.jpa.repository.Modifying
    @Query("""
            update ItemPedido i set i.costoUnitario = :costo
            where i.itemLista.id = :itemListaId
              and i.pedido.id in (select p.id from Pedido p where p.estado <> com.distribuidora.pedidos.EstadoPedido.CANCELADO)
            """)
    void actualizarCostoDeItem(@Param("itemListaId") Long itemListaId, @Param("costo") java.math.BigDecimal costo);
}
