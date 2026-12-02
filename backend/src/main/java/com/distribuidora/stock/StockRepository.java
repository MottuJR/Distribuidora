package com.distribuidora.stock;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StockRepository extends JpaRepository<Stock, Long> {

    @Query("select s from Stock s join fetch s.producto p join fetch p.proveedor left join fetch p.categoria order by p.nombre")
    List<Stock> findTodos();

    /** Bloquea la fila: dos vendedores no pueden llevarse la misma última unidad. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Stock s where s.productoId = :productoId")
    Optional<Stock> findParaMover(Long productoId);
}
