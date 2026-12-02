package com.distribuidora.cobros;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CobroRepository extends JpaRepository<Cobro, Long> {

    @Query("""
            select distinct c from Cobro c
            join fetch c.cliente join fetch c.usuario left join fetch c.pedido left join fetch c.anuladoPor
            left join fetch c.medios m left join fetch m.cuentaDestino
            where (:clienteId is null or c.cliente.id = :clienteId)
              and c.fecha >= :desde and c.fecha < :hasta
            order by c.fecha desc
            """)
    List<Cobro> buscar(@Param("clienteId") Long clienteId, @Param("desde") Instant desde, @Param("hasta") Instant hasta);

    @Query("""
            select c from Cobro c join fetch c.cliente join fetch c.usuario left join fetch c.pedido
            left join fetch c.medios m left join fetch m.cuentaDestino
            where c.id = :id
            """)
    Optional<Cobro> findCompleto(@Param("id") Long id);

    @Query("select c.cliente.id, sum(c.total) from Cobro c where c.anulado = false group by c.cliente.id")
    List<Object[]> totalCobradoPorCliente();

    @Query("select m from MedioCobro m join fetch m.cobro c where m.id = :medioId")
    Optional<MedioCobro> findMedio(@Param("medioId") Long medioId);
}
