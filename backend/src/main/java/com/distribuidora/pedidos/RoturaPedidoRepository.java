package com.distribuidora.pedidos;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RoturaPedidoRepository extends JpaRepository<RoturaPedido, Long> {

    @Query("select r from RoturaPedido r left join fetch r.usuario where r.pedido.id = :pedidoId order by r.fecha")
    List<RoturaPedido> findDePedido(Long pedidoId);
}
