package com.distribuidora.notascredito;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface NotaCreditoRepository extends JpaRepository<NotaCredito, Long> {

    @Query("select distinct n from NotaCredito n join fetch n.cliente join fetch n.usuario left join fetch n.items where n.id = :id")
    Optional<NotaCredito> findCompleta(@Param("id") Long id);

    @Query("select n from NotaCredito n join fetch n.usuario where n.cliente.id = :clienteId order by n.fecha")
    List<NotaCredito> findDeCliente(@Param("clienteId") Long clienteId);

    @Query("select distinct n from NotaCredito n left join fetch n.items where n.pedidoId = :pedidoId and n.anulada = false")
    List<NotaCredito> findVigentesDePedido(@Param("pedidoId") Long pedidoId);

    /** clienteId, total de notas vigentes. */
    @Query("select n.cliente.id, sum(n.total) from NotaCredito n where n.anulada = false group by n.cliente.id")
    List<Object[]> totalPorCliente();
}
