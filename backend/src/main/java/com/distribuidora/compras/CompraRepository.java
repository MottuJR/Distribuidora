package com.distribuidora.compras;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CompraRepository extends JpaRepository<Compra, Long> {

    Optional<Compra> findByListaId(Long listaId);

    @Query("select c from Compra c join fetch c.proveedor join fetch c.lista left join fetch c.usuario order by c.fecha desc")
    List<Compra> findAllConProveedor();
}
