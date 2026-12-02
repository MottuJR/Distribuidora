package com.distribuidora.cobros;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CuentaDestinoRepository extends JpaRepository<CuentaDestino, Long> {

    List<CuentaDestino> findAllByOrderByNombreAsc();

    boolean existsByNombreIgnoreCase(String nombre);

    boolean existsByNombreIgnoreCaseAndIdNot(String nombre, Long id);
}
