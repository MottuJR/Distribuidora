package com.distribuidora.empleados;

import com.distribuidora.empleados.dto.ConsumoRequest;
import com.distribuidora.empleados.dto.ConsumoResponse;
import com.distribuidora.empleados.dto.CuentaEmpleado;
import com.distribuidora.empleados.dto.EmpleadoResponse;
import com.distribuidora.empleados.dto.MargenRequest;
import com.distribuidora.empleados.dto.MotivoRequest;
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

/**
 * Empleados: el dueño ve la cuenta de cada uno (pagos y consumos) y decide qué hacer con lo que sacan.
 * El depósito registra lo que sacan. Cada empleado ve su propia cuenta en "Mi cuenta".
 */
@RestController
@RequestMapping("/api")
public class EmpleadoController {

    private final EmpleadoService empleadoService;
    private final ConsumoService consumoService;

    public EmpleadoController(EmpleadoService empleadoService, ConsumoService consumoService) {
        this.empleadoService = empleadoService;
        this.consumoService = consumoService;
    }

    @GetMapping("/empleados")
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO')")
    public List<EmpleadoResponse> listar(org.springframework.security.core.Authentication auth) {
        List<EmpleadoResponse> empleados = empleadoService.listar();
        if (auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_DUENO"))) return empleados;
        // El depósito solo necesita los nombres para anotar lo que sacan: no ve lo que debe cada uno.
        return empleados.stream().map(e -> new EmpleadoResponse(e.id(), e.nombre(), e.rol(), e.activo(), e.margenConsumo(), 0,
                java.math.BigDecimal.ZERO)).toList();
    }

    @GetMapping("/empleados/{id}/cuenta")
    @PreAuthorize("hasRole('DUENO')")
    public CuentaEmpleado cuenta(@PathVariable Long id) {
        return empleadoService.cuenta(id);
    }

    @GetMapping("/mi-cuenta")
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
    public CuentaEmpleado miCuenta(Principal principal) {
        return empleadoService.miCuenta(principal.getName());
    }

    @GetMapping("/mi-cuenta/deposito")
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
    public List<com.distribuidora.empleados.dto.ProductoParaSacar> paraSacar(Principal principal) {
        return consumoService.paraSacar(principal.getName());
    }

    @PostMapping("/mi-cuenta/consumos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
    public ConsumoResponse registrarMio(@Valid @RequestBody ConsumoRequest request, Principal principal) {
        return consumoService.registrarMio(principal.getName(), request);
    }

    @PutMapping("/empleados/{id}/margen")
    @PreAuthorize("hasRole('DUENO')")
    public EmpleadoResponse margen(@PathVariable Long id, @Valid @RequestBody MargenRequest request, Principal principal) {
        return empleadoService.actualizarMargen(id, request.margen(), principal.getName());
    }

    @PostMapping("/empleados/{id}/consumos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO')")
    public ConsumoResponse registrarConsumo(@PathVariable Long id, @Valid @RequestBody ConsumoRequest request,
                                            Principal principal) {
        return consumoService.registrar(id, request, principal.getName());
    }

    @PostMapping("/consumos/{id}/anular")
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO')")
    public ConsumoResponse anular(@PathVariable Long id, @Valid @RequestBody MotivoRequest request, Principal principal) {
        return consumoService.anular(id, request.motivo(), principal.getName());
    }

    @PostMapping("/consumos/{id}/bonificar")
    @PreAuthorize("hasRole('DUENO')")
    public ConsumoResponse bonificar(@PathVariable Long id, @Valid @RequestBody MotivoRequest request, Principal principal) {
        return consumoService.bonificar(id, request.motivo(), principal.getName());
    }
}
