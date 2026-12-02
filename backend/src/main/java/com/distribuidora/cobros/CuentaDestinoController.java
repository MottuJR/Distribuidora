package com.distribuidora.cobros;

import com.distribuidora.cobros.dto.CuentaDestinoDto;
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

@RestController
@RequestMapping("/api/cuentas-destino")
@PreAuthorize("hasRole('DUENO')")
public class CuentaDestinoController {

    private final CuentaDestinoService service;

    public CuentaDestinoController(CuentaDestinoService service) {
        this.service = service;
    }

    /** El vendedor las necesita para elegir a qué cuenta le transfirieron. */
    @GetMapping
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
    public List<CuentaDestinoDto> listar() {
        return service.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CuentaDestinoDto crear(@Valid @RequestBody CuentaDestinoDto dto, Principal principal) {
        return service.crear(dto, principal.getName());
    }

    @PutMapping("/{id}")
    public CuentaDestinoDto actualizar(@PathVariable Long id, @Valid @RequestBody CuentaDestinoDto dto, Principal principal) {
        return service.actualizar(id, dto, principal.getName());
    }
}
