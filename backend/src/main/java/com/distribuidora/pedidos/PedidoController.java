package com.distribuidora.pedidos;

import com.distribuidora.pedidos.dto.BultoConsolidado;
import com.distribuidora.pedidos.dto.PedidoRequest;
import com.distribuidora.pedidos.dto.PedidoResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/pedidos")
@PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
public class PedidoController {

    private final PedidoService pedidoService;

    public PedidoController(PedidoService pedidoService) {
        this.pedidoService = pedidoService;
    }

    @GetMapping
    public List<PedidoResponse> buscar(@RequestParam(required = false) Long clienteId,
                                       @RequestParam(required = false) Long vendedorId,
                                       @RequestParam(required = false) EstadoPedido estado,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                       Principal principal) {
        return pedidoService.buscar(clienteId, vendedorId, estado, desde, hasta, principal.getName());
    }

    /** Lo pedido en la semana por producto, pasado a bultos (para ver los bultos abiertos). */
    @GetMapping("/bultos")
    public List<BultoConsolidado> bultosDeLaSemana() {
        return pedidoService.bultosDeLaSemana();
    }

    @GetMapping("/{id}")
    public PedidoResponse detalle(@PathVariable Long id, Principal principal) {
        return pedidoService.detalle(id, principal.getName());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
    public PedidoResponse crear(@Valid @RequestBody PedidoRequest request, Principal principal) {
        return pedidoService.crear(request, principal.getName());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
    public PedidoResponse actualizar(@PathVariable Long id, @Valid @RequestBody PedidoRequest request, Principal principal) {
        return pedidoService.actualizar(id, request, principal.getName());
    }

    @PostMapping("/{id}/entregar")
    @PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
    public PedidoResponse entregar(@PathVariable Long id, Principal principal) {
        return pedidoService.entregar(id, principal.getName());
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
    public PedidoResponse cancelar(@PathVariable Long id, Principal principal) {
        return pedidoService.cancelar(id, principal.getName());
    }
}
