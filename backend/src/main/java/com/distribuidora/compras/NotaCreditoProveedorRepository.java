package com.distribuidora.compras;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface NotaCreditoProveedorRepository extends JpaRepository<NotaCreditoProveedor, Long> {

    Optional<NotaCreditoProveedor> findByCompraId(Long compraId);

    List<NotaCreditoProveedor> findByCompraAplicadaIdOrderByFecha(Long compraId);

    /** Las que todavía no se aplicaron, de un proveedor. */
    @Query("select n from NotaCreditoProveedor n where n.proveedor.id = :proveedorId and n.compraAplicada is null order by n.fecha")
    List<NotaCreditoProveedor> pendientesDe(Long proveedorId);

    @Query("select n from NotaCreditoProveedor n where n.compraAplicada is null order by n.fecha")
    List<NotaCreditoProveedor> pendientes();
}
