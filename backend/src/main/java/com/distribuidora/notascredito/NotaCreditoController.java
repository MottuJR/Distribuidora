package com.distribuidora.notascredito;

import com.distribuidora.notascredito.dto.AnularNotaRequest;
import com.distribuidora.notascredito.dto.LineaAcreditable;
import com.distribuidora.notascredito.dto.NotaCreditoRequest;
import com.distribuidora.notascredito.dto.NotaCreditoResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/** Notas de crédito a clientes. Por ahora solo el dueño. */
@RestController
@RequestMapping("/api/notas-credito")
@PreAuthorize("hasRole('DUENO')")
public class NotaCreditoController {

    private final NotaCreditoService service;

    public NotaCreditoController(NotaCreditoService service) {
        this.service = service;
    }

    @GetMapping
    public List<NotaCreditoResponse> deCliente(@RequestParam Long clienteId) {
        return service.deCliente(clienteId);
    }

    @GetMapping("/{id}")
    public NotaCreditoResponse detalle(@PathVariable Long id) {
        return service.detalle(id);
    }

    @GetMapping("/pedido/{pedidoId}")
    public List<LineaAcreditable> acreditable(@PathVariable Long pedidoId) {
        return service.acreditable(pedidoId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NotaCreditoResponse crear(@Valid @RequestBody NotaCreditoRequest request, Principal principal) {
        return service.crear(request, principal.getName());
    }

    @PostMapping("/{id}/anular")
    public NotaCreditoResponse anular(@PathVariable Long id, @Valid @RequestBody AnularNotaRequest request, Principal principal) {
        return service.anular(id, request.motivo(), principal.getName());
    }
}
