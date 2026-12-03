package com.distribuidora.clientes;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MargenClienteRepository extends JpaRepository<MargenCliente, Long> {

    List<MargenCliente> findByClienteId(Long clienteId);

    void deleteByClienteId(Long clienteId);
}
