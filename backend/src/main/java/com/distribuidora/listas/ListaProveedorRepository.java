package com.distribuidora.listas;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ListaProveedorRepository extends JpaRepository<ListaProveedor, Long> {

    Optional<ListaProveedor> findByProveedorIdAndEstado(Long proveedorId, EstadoLista estado);

    @Query("select l from ListaProveedor l join fetch l.proveedor left join fetch l.usuario order by l.fechaCarga desc")
    List<ListaProveedor> findAllConProveedor();
}
