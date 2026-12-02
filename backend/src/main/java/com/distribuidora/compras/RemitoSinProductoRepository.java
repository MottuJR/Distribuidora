package com.distribuidora.compras;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RemitoSinProductoRepository extends JpaRepository<RemitoSinProducto, Long> {

    List<RemitoSinProducto> findByCompraIdOrderById(Long compraId);

    @Modifying
    @Query("delete from RemitoSinProducto r where r.compraId = :compraId")
    void borrarDeCompra(Long compraId);
}
