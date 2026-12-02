package com.distribuidora.stock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MovimientoStockRepository extends JpaRepository<MovimientoStock, Long> {

    @Query("select m from MovimientoStock m left join fetch m.usuario where m.producto.id = :productoId order by m.fecha desc, m.id desc")
    List<MovimientoStock> findDeProducto(Long productoId);
}
