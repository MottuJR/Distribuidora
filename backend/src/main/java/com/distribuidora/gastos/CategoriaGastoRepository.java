package com.distribuidora.gastos;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategoriaGastoRepository extends JpaRepository<CategoriaGasto, Long> {

    List<CategoriaGasto> findAllByOrderByNombreAsc();

    boolean existsByNombreIgnoreCase(String nombre);
}
