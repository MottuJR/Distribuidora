package com.distribuidora.catalogo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Long> {

    @Query("""
            select p from Producto p
            join fetch p.proveedor
            left join fetch p.categoria
            where (:proveedorId is null or p.proveedor.id = :proveedorId)
              and (:categoriaId is null or p.categoria.id = :categoriaId)
              and (:sinCategoria = false or p.categoria is null)
              and (:estado is null or p.estadoRevision = :estado)
            order by p.nombre
            """)
    List<Producto> buscar(@Param("proveedorId") Long proveedorId,
                          @Param("categoriaId") Long categoriaId,
                          @Param("sinCategoria") boolean sinCategoria,
                          @Param("estado") EstadoRevision estado);

    List<Producto> findByProveedorIdAndCodigoBarrasIn(Long proveedorId, Collection<String> codigos);

    long countByEstadoRevision(EstadoRevision estado);
}
