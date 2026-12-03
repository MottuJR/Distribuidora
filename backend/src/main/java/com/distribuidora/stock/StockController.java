package com.distribuidora.stock;

import com.distribuidora.stock.dto.AjusteStockRequest;
import com.distribuidora.stock.dto.MovimientoStockResponse;
import com.distribuidora.stock.dto.StockResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/stock")
@PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO')")
public class StockController {

    private final StockService stockService;
    private final com.distribuidora.clientes.MargenClienteService margenClienteService;

    public StockController(StockService stockService, com.distribuidora.clientes.MargenClienteService margenClienteService) {
        this.margenClienteService = margenClienteService;
        this.stockService = stockService;
    }

    /** Costos y valor a costo solo para el dueño. */
    @GetMapping
    public List<StockResponse> listar(Authentication auth) {
        return stockService.listar(auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_DUENO")));
    }

    /** Lo que se puede vender del depósito al tomar un pedido (el vendedor no ve costos). */
    @GetMapping("/disponible")
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
    public List<StockResponse> disponibles(@org.springframework.web.bind.annotation.RequestParam(required = false) Long clienteId,
                                           Authentication auth) {
        boolean veCostos = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_DUENO"));
        return stockService.disponibles(veCostos, margenClienteService.porProveedor(clienteId));
    }

    @GetMapping("/{productoId}/movimientos")
    public List<MovimientoStockResponse> movimientos(@PathVariable Long productoId) {
        return stockService.movimientos(productoId);
    }

    @PostMapping("/{productoId}/ajuste")
    public StockResponse ajustar(@PathVariable Long productoId, @Valid @RequestBody AjusteStockRequest request,
                                 Authentication auth) {
        return stockService.ajustar(productoId, request, auth.getName(),
                auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_DUENO")));
    }
}
