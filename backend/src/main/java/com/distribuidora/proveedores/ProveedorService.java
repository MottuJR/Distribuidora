package com.distribuidora.proveedores;

import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.proveedores.dto.ProveedorRequest;
import com.distribuidora.proveedores.dto.ProveedorResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProveedorService {

    private final ProveedorRepository proveedorRepository;
    private final AuditoriaService auditoriaService;

    public ProveedorService(ProveedorRepository proveedorRepository, AuditoriaService auditoriaService) {
        this.proveedorRepository = proveedorRepository;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public List<ProveedorResponse> listar() {
        return proveedorRepository.findAllByOrderByNombreAsc().stream().map(ProveedorResponse::from).toList();
    }

    /** Para otros módulos (listas): devuelve la entidad o 404. */
    @Transactional(readOnly = true)
    public Proveedor obtener(Long id) {
        return proveedorRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Proveedor no encontrado: " + id));
    }

    @Transactional
    public ProveedorResponse crear(ProveedorRequest request, String emailUsuario) {
        String nombre = request.nombre().trim();
        if (proveedorRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictoException("Ya existe un proveedor con ese nombre");
        }
        Proveedor proveedor = new Proveedor(nombre);
        aplicar(proveedor, request);
        proveedor = proveedorRepository.save(proveedor);
        auditoriaService.registrar(emailUsuario, "Proveedor", proveedor.getId(), AccionAuditoria.CREAR, "Alta de " + nombre);
        return ProveedorResponse.from(proveedor);
    }

    @Transactional
    public ProveedorResponse actualizar(Long id, ProveedorRequest request, String emailUsuario) {
        Proveedor proveedor = obtener(id);
        String nombre = request.nombre().trim();
        if (proveedorRepository.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw new ConflictoException("Ya existe un proveedor con ese nombre");
        }
        proveedor.setNombre(nombre);
        aplicar(proveedor, request);
        auditoriaService.registrar(emailUsuario, "Proveedor", id, AccionAuditoria.ACTUALIZAR, "Edición de " + nombre);
        return ProveedorResponse.from(proveedor);
    }

    @Transactional
    public ProveedorResponse cambiarMargen(Long id, java.math.BigDecimal margen, String emailUsuario) {
        Proveedor proveedor = obtener(id);
        java.math.BigDecimal antes = proveedor.getMargenPorcentaje();
        proveedor.setMargenPorcentaje(margen);
        auditoriaService.registrar(emailUsuario, "Proveedor", id, AccionAuditoria.ACTUALIZAR,
                "Margen de " + proveedor.getNombre() + ": " + (antes == null ? "general" : antes.stripTrailingZeros().toPlainString() + "%")
                        + " → " + (margen == null ? "general" : margen.stripTrailingZeros().toPlainString() + "%"));
        return ProveedorResponse.from(proveedor);
    }

    private void aplicar(Proveedor proveedor, ProveedorRequest request) {
        proveedor.setContacto(vacioANull(request.contacto()));
        proveedor.setTelefono(vacioANull(request.telefono()));
        proveedor.setEmail(vacioANull(request.email()));
        if (request.activo() != null) {
            proveedor.setActivo(request.activo());
        }
        if (request.vendeSuelto() != null) {
            proveedor.setVendeSuelto(request.vendeSuelto());
        }
    }

    private static String vacioANull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
