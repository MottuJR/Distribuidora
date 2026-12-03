package com.distribuidora.clientes;

import com.distribuidora.clientes.dto.MargenClienteDto;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.proveedores.Proveedor;
import com.distribuidora.proveedores.ProveedorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Márgenes especiales por cliente y proveedor (ej. EMACOR: 2% en Mariano Max). Para ese cliente, todo lo de
 * ese proveedor se vende al costo + ese margen, sin importar el del producto, la categoría o el general.
 */
@Service
public class MargenClienteService {

    private final MargenClienteRepository repository;
    private final ProveedorRepository proveedorRepository;
    private final ClienteService clienteService;
    private final AuditoriaService auditoriaService;

    public MargenClienteService(MargenClienteRepository repository, ProveedorRepository proveedorRepository,
                                ClienteService clienteService, AuditoriaService auditoriaService) {
        this.repository = repository;
        this.proveedorRepository = proveedorRepository;
        this.clienteService = clienteService;
        this.auditoriaService = auditoriaService;
    }

    /** proveedorId → margen del cliente. Vacío si no tiene (o si no hay cliente). */
    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> porProveedor(Long clienteId) {
        if (clienteId == null) return Map.of();
        return repository.findByClienteId(clienteId).stream()
                .collect(Collectors.toMap(MargenCliente::getProveedorId, MargenCliente::getMargenPorcentaje));
    }

    @Transactional(readOnly = true)
    public List<MargenClienteDto> listar(Long clienteId) {
        clienteService.obtener(clienteId);
        Map<Long, String> nombres = proveedorRepository.findAll().stream()
                .collect(Collectors.toMap(Proveedor::getId, Proveedor::getNombre));
        return repository.findByClienteId(clienteId).stream()
                .map(m -> new MargenClienteDto(m.getProveedorId(), nombres.get(m.getProveedorId()), m.getMargenPorcentaje()))
                .sorted(Comparator.comparing(MargenClienteDto::proveedorNombre, Comparator.nullsLast(String::compareTo)))
                .toList();
    }

    /** Reemplaza todos los márgenes especiales del cliente (lista vacía: vuelve a los normales). */
    @Transactional
    public List<MargenClienteDto> reemplazar(Long clienteId, List<MargenClienteDto> margenes, String emailUsuario) {
        Cliente cliente = clienteService.obtener(clienteId);
        Set<Long> vistos = new HashSet<>();
        for (MargenClienteDto m : margenes) {
            if (!vistos.add(m.proveedorId())) {
                throw new ValidacionNegocioException("Hay un proveedor repetido");
            }
            if (!proveedorRepository.existsById(m.proveedorId())) {
                throw new ValidacionNegocioException("Proveedor no encontrado: " + m.proveedorId());
            }
        }
        repository.deleteByClienteId(clienteId);
        repository.flush();
        margenes.forEach(m -> repository.save(new MargenCliente(clienteId, m.proveedorId(), m.margenPorcentaje())));
        List<MargenClienteDto> resultado = listar(clienteId);
        String detalle = resultado.isEmpty() ? "sin márgenes especiales"
                : resultado.stream().map(m -> m.proveedorNombre() + " " + m.margenPorcentaje().stripTrailingZeros().toPlainString() + "%")
                .collect(Collectors.joining(", "));
        auditoriaService.registrar(emailUsuario, "Cliente", clienteId, AccionAuditoria.ACTUALIZAR,
                "Márgenes especiales de " + cliente.getNombre() + ": " + detalle);
        return resultado;
    }
}
