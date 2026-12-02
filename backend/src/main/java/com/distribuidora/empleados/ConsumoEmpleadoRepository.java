package com.distribuidora.empleados;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface ConsumoEmpleadoRepository extends JpaRepository<ConsumoEmpleado, Long> {

    @Query("""
            select c from ConsumoEmpleado c join fetch c.producto join fetch c.usuario left join fetch c.resueltoPor
            where c.empleado.id = :empleadoId order by c.fecha desc, c.id desc
            """)
    List<ConsumoEmpleado> findDeEmpleado(Long empleadoId);

    @Query("select c from ConsumoEmpleado c where c.id in :ids")
    List<ConsumoEmpleado> findByIds(Collection<Long> ids);

    List<ConsumoEmpleado> findByGastoId(Long gastoId);

    /** Por empleado: [empleadoId, cantidad de consumos pendientes, total pendiente]. */
    @Query("""
            select c.empleado.id, count(c), sum(c.total) from ConsumoEmpleado c
            where c.estado = com.distribuidora.empleados.EstadoConsumo.PENDIENTE group by c.empleado.id
            """)
    List<Object[]> pendientesPorEmpleado();
}
