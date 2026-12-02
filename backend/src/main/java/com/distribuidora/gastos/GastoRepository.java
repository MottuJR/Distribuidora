package com.distribuidora.gastos;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface GastoRepository extends JpaRepository<Gasto, Long> {

    @Query("""
            select g from Gasto g join fetch g.categoria join fetch g.usuario left join fetch g.cuenta
            where g.fecha between :desde and :hasta and (:categoriaId is null or g.categoria.id = :categoriaId)
            order by g.fecha desc, g.id desc
            """)
    List<Gasto> buscar(LocalDate desde, LocalDate hasta, Long categoriaId);
}
