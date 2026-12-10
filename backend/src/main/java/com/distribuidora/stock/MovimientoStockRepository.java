package com.distribuidora.stock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MovimientoStockRepository extends JpaRepository<MovimientoStock, Long> {

    @Query("select m from MovimientoStock m left join fetch m.usuario where m.producto.id = :productoId order by m.fecha desc, m.id desc")
    List<MovimientoStock> findDeProducto(Long productoId);

    /** Por producto, lo que entró neto al depósito con una compra (id producto, unidades). */
    @Query("select m.producto.id, sum(m.cantidad) from MovimientoStock m where m.compraId = :compraId and m.tipo = com.distribuidora.stock.TipoMovimientoStock.COMPRA group by m.producto.id")
    List<Object[]> netoDeCompra(Long compraId);

    /**
     * Unidades que entraron al depósito por sacarlas de un pedido cuando la mercadería ya había llegado, desde una
     * fecha: al reabrir la recepción se volverían a contar como sobrante.
     */
    @Query("""
            select coalesce(sum(m.cantidad), 0) from MovimientoStock m
            where m.tipo = com.distribuidora.stock.TipoMovimientoStock.PEDIDO and m.cantidad > 0 and m.motivo like 'Sacado del pedido%'
              and m.fecha >= :desde and m.producto.id in :productoIds
            """)
    long sacadosDePedidosDesde(java.time.Instant desde, java.util.Collection<Long> productoIds);
}
