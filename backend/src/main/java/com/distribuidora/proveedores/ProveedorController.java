package com.distribuidora.proveedores;

import com.distribuidora.proveedores.dto.ProveedorRequest;
import com.distribuidora.proveedores.dto.ProveedorResponse;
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
@RequestMapping("/api/proveedores")
@PreAuthorize("hasRole('DUENO')")
public class ProveedorController {

    private final ProveedorService proveedorService;

    public ProveedorController(ProveedorService proveedorService) {
        this.proveedorService = proveedorService;
    }

    @GetMapping
    public List<ProveedorResponse> listar() {
        return proveedorService.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProveedorResponse crear(@Valid @RequestBody ProveedorRequest request, Principal principal) {
        return proveedorService.crear(request, principal.getName());
    }

    @PutMapping("/{id}/margen")
    public ProveedorResponse cambiarMargen(@PathVariable Long id,
                                           @Valid @RequestBody com.distribuidora.proveedores.dto.MargenProveedorRequest request,
                                           Principal principal) {
        return proveedorService.cambiarMargen(id, request.margenPorcentaje(), principal.getName());
    }

    @PutMapping("/{id}")
    public ProveedorResponse actualizar(@PathVariable Long id, @Valid @RequestBody ProveedorRequest request, Principal principal) {
        return proveedorService.actualizar(id, request, principal.getName());
    }
}
