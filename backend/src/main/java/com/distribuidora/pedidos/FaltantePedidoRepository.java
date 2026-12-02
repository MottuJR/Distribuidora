package com.distribuidora.pedidos;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface FaltantePedidoRepository extends JpaRepository<FaltantePedido, Long> {

    @Query("select f from FaltantePedido f where f.pedido.id = :pedidoId order by f.id")
    List<FaltantePedido> findDePedido(Long pedidoId);

    @Query("select f from FaltantePedido f join fetch f.pedido p join fetch p.cliente where f.compraId = :compraId order by f.id")
    List<FaltantePedido> findDeCompra(Long compraId);

    @Query("select f from FaltantePedido f where f.pedido.id = :pedidoId and f.itemLista.id = :itemListaId and f.compraId = :compraId")
    Optional<FaltantePedido> findDe(Long pedidoId, Long itemListaId, Long compraId);
}
