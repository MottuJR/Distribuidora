package com.distribuidora.clientes;

import com.distribuidora.clientes.dto.ClienteRequest;
import com.distribuidora.clientes.dto.ClienteResponse;
import com.distribuidora.clientes.dto.MargenClienteDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/** El vendedor también da de alta y edita clientes (los carga en la calle). */
@RestController
@RequestMapping("/api/clientes")
@PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
public class ClienteController {

    private final ClienteService clienteService;
    private final MargenClienteService margenClienteService;

    public ClienteController(ClienteService clienteService, MargenClienteService margenClienteService) {
        this.clienteService = clienteService;
        this.margenClienteService = margenClienteService;
    }

    /** Márgenes especiales por proveedor: solo el dueño (son márgenes). */
    @GetMapping("/{id}/margenes")
    @PreAuthorize("hasRole('DUENO')")
    public List<MargenClienteDto> margenes(@PathVariable Long id) {
        return margenClienteService.listar(id);
    }

    @PutMapping("/{id}/margenes")
    @PreAuthorize("hasRole('DUENO')")
    public List<MargenClienteDto> guardarMargenes(@PathVariable Long id, @RequestBody List<@Valid MargenClienteDto> margenes,
                                                  Principal principal) {
        return margenClienteService.reemplazar(id, margenes, principal.getName());
    }

    @GetMapping
    public List<ClienteResponse> listar() {
        return clienteService.listar();
    }

    @GetMapping("/{id}")
    public ClienteResponse consultar(@PathVariable Long id) {
        return clienteService.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
    public ClienteResponse crear(@Valid @RequestBody ClienteRequest request, Principal principal) {
        return clienteService.crear(request, principal.getName());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
    public ClienteResponse actualizar(@PathVariable Long id, @Valid @RequestBody ClienteRequest request, Principal principal) {
        return clienteService.actualizar(id, request, principal.getName());
    }
}
