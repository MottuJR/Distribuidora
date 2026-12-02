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

    public StockController(StockService stockService) {
        this.stockService = stockService;
    }

    @GetMapping
    public List<StockResponse> listar() {
        return stockService.listar(true);
    }

    /** Lo que se puede vender del depósito al tomar un pedido (el vendedor no ve costos). */
    @GetMapping("/disponible")
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
    public List<StockResponse> disponibles(Authentication auth) {
        boolean veCostos = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_DUENO") || a.getAuthority().equals("ROLE_DEPOSITO"));
        return stockService.disponibles(veCostos);
    }

    @GetMapping("/{productoId}/movimientos")
    public List<MovimientoStockResponse> movimientos(@PathVariable Long productoId) {
        return stockService.movimientos(productoId);
    }

    @PostMapping("/{productoId}/ajuste")
    public StockResponse ajustar(@PathVariable Long productoId, @Valid @RequestBody AjusteStockRequest request,
                                 Authentication auth) {
        return stockService.ajustar(productoId, request, auth.getName());
    }
}
