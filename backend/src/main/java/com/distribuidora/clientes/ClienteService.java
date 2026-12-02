package com.distribuidora.clientes;

import com.distribuidora.clientes.dto.ClienteRequest;
import com.distribuidora.clientes.dto.ClienteResponse;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final AuditoriaService auditoriaService;

    public ClienteService(ClienteRepository clienteRepository, AuditoriaService auditoriaService) {
        this.clienteRepository = clienteRepository;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public List<ClienteResponse> listar() {
        return clienteRepository.findAllByOrderByNombreAsc().stream().map(ClienteResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ClienteResponse consultar(Long id) {
        return ClienteResponse.from(obtener(id));
    }

    /** Para otros módulos (pedidos): la entidad o 404. */
    @Transactional(readOnly = true)
    public Cliente obtener(Long id) {
        return clienteRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado: " + id));
    }

    @Transactional
    public ClienteResponse crear(ClienteRequest request, String emailUsuario) {
        Cliente cliente = new Cliente(request.nombre().trim());
        aplicar(cliente, request);
        cliente = clienteRepository.save(cliente);
        auditoriaService.registrar(emailUsuario, "Cliente", cliente.getId(), AccionAuditoria.CREAR, "Alta de " + cliente.getNombre());
        return ClienteResponse.from(cliente);
    }

    @Transactional
    public ClienteResponse actualizar(Long id, ClienteRequest request, String emailUsuario) {
        Cliente cliente = obtener(id);
        cliente.setNombre(request.nombre().trim());
        aplicar(cliente, request);
        if (request.activo() != null) {
            cliente.setActivo(request.activo());
        }
        auditoriaService.registrar(emailUsuario, "Cliente", id, AccionAuditoria.ACTUALIZAR, "Edición de " + cliente.getNombre());
        return ClienteResponse.from(cliente);
    }

    private void aplicar(Cliente c, ClienteRequest r) {
        c.setTelefono(vacioANull(r.telefono()));
        c.setDireccion(vacioANull(r.direccion()));
        c.setLocalidad(vacioANull(r.localidad()));
        c.setCuit(vacioANull(r.cuit()));
        c.setEmail(vacioANull(r.email()));
        c.setNotas(vacioANull(r.notas()));
    }

    private static String vacioANull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
