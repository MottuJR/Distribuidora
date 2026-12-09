package com.distribuidora.clientes;

import com.distribuidora.catalogo.Categoria;
import com.distribuidora.catalogo.CategoriaRepository;
import com.distribuidora.catalogo.MargenesCliente;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Márgenes especiales por cliente: por proveedor (ej. EMACOR: 2% en todo Mariano Max) y por categoría, de cualquier
 * proveedor (ej. EMACOR: Sodas 3%). Para ese cliente pisan el margen del producto, la categoría y el general; si un
 * producto cae en las dos, gana la categoría por ser más puntual.
 */
@Service
public class MargenClienteService {

    private final MargenClienteRepository repository;
    private final ProveedorRepository proveedorRepository;
    private final CategoriaRepository categoriaRepository;
    private final ClienteService clienteService;
    private final AuditoriaService auditoriaService;

    public MargenClienteService(MargenClienteRepository repository, ProveedorRepository proveedorRepository,
                                CategoriaRepository categoriaRepository, ClienteService clienteService,
                                AuditoriaService auditoriaService) {
        this.repository = repository;
        this.proveedorRepository = proveedorRepository;
        this.categoriaRepository = categoriaRepository;
        this.clienteService = clienteService;
        this.auditoriaService = auditoriaService;
    }

    /** Los márgenes especiales del cliente para calcular precios. NINGUNO si no tiene (o si no hay cliente). */
    @Transactional(readOnly = true)
    public MargenesCliente margenesDe(Long clienteId) {
        if (clienteId == null) return MargenesCliente.NINGUNO;
        Map<Long, BigDecimal> porProveedor = new HashMap<>();
        Map<Long, BigDecimal> porCategoria = new HashMap<>();
        for (MargenCliente m : repository.findByClienteId(clienteId)) {
            if (m.getCategoriaId() != null) porCategoria.put(m.getCategoriaId(), m.getMargenPorcentaje());
            else porProveedor.put(m.getProveedorId(), m.getMargenPorcentaje());
        }
        return new MargenesCliente(porProveedor, porCategoria);
    }

    /** Primero los de proveedor y después los de categoría, cada grupo por nombre. */
    @Transactional(readOnly = true)
    public List<MargenClienteDto> listar(Long clienteId) {
        clienteService.obtener(clienteId);
        Map<Long, String> proveedores = proveedorRepository.findAll().stream()
                .collect(Collectors.toMap(Proveedor::getId, Proveedor::getNombre));
        Map<Long, String> categorias = categoriaRepository.findAll().stream()
                .collect(Collectors.toMap(Categoria::getId, Categoria::getNombre));
        return repository.findByClienteId(clienteId).stream()
                .map(m -> new MargenClienteDto(m.getProveedorId(), proveedores.get(m.getProveedorId()),
                        m.getCategoriaId(), categorias.get(m.getCategoriaId()), m.getMargenPorcentaje()))
                .sorted(Comparator.comparing((MargenClienteDto m) -> m.categoriaId() != null)
                        .thenComparing(m -> m.categoriaId() != null ? m.categoriaNombre() : m.proveedorNombre(),
                                Comparator.nullsLast(String::compareTo)))
                .toList();
    }

    /** Reemplaza todos los márgenes especiales del cliente (lista vacía: vuelve a los normales). */
    @Transactional
    public List<MargenClienteDto> reemplazar(Long clienteId, List<MargenClienteDto> margenes, String emailUsuario) {
        Cliente cliente = clienteService.obtener(clienteId);
        Set<String> vistos = new HashSet<>();
        for (MargenClienteDto m : margenes) {
            if ((m.proveedorId() == null) == (m.categoriaId() == null)) {
                throw new ValidacionNegocioException("Cada margen especial es de un proveedor o de una categoría");
            }
            if (m.proveedorId() != null) {
                if (!vistos.add("P" + m.proveedorId())) throw new ValidacionNegocioException("Hay un proveedor repetido");
                if (!proveedorRepository.existsById(m.proveedorId())) {
                    throw new ValidacionNegocioException("Proveedor no encontrado: " + m.proveedorId());
                }
            } else {
                if (!vistos.add("C" + m.categoriaId())) throw new ValidacionNegocioException("Hay una categoría repetida");
                if (!categoriaRepository.existsById(m.categoriaId())) {
                    throw new ValidacionNegocioException("Categoría no encontrada: " + m.categoriaId());
                }
            }
        }
        repository.deleteByClienteId(clienteId);
        repository.flush();
        margenes.forEach(m -> repository.save(new MargenCliente(clienteId, m.proveedorId(), m.categoriaId(), m.margenPorcentaje())));
        List<MargenClienteDto> resultado = listar(clienteId);
        String detalle = resultado.isEmpty() ? "sin márgenes especiales"
                : resultado.stream().map(m -> (m.categoriaId() != null ? "categoría " + m.categoriaNombre() : m.proveedorNombre())
                        + " " + m.margenPorcentaje().stripTrailingZeros().toPlainString() + "%")
                .collect(Collectors.joining(", "));
        auditoriaService.registrar(emailUsuario, "Cliente", clienteId, AccionAuditoria.ACTUALIZAR,
                "Márgenes especiales de " + cliente.getNombre() + ": " + detalle);
        return resultado;
    }
}
