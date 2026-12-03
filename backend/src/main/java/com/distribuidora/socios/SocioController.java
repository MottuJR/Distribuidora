package com.distribuidora.socios;

import com.distribuidora.socios.dto.AnularMovimientoSocioRequest;
import com.distribuidora.socios.dto.CuentaSocioResponse;
import com.distribuidora.socios.dto.MovimientoSocioRequest;
import com.distribuidora.socios.dto.SocioRequest;
import com.distribuidora.socios.dto.SocioResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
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

/** Socios, su saldo y sus movimientos. Solo el dueño. */
@RestController
@RequestMapping("/api/socios")
@PreAuthorize("hasRole('DUENO')")
public class SocioController {

    private final SocioService service;

    public SocioController(SocioService service) {
        this.service = service;
    }

    @GetMapping
    public List<SocioResponse> listar() {
        return service.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SocioResponse crear(@Valid @RequestBody SocioRequest request, Principal principal) {
        return service.crear(request, principal.getName());
    }

    @PutMapping("/{id}")
    public SocioResponse actualizar(@PathVariable Long id, @Valid @RequestBody SocioRequest request, Principal principal) {
        return service.actualizar(id, request, principal.getName());
    }

    @GetMapping("/{id}/cuenta")
    public CuentaSocioResponse cuenta(@PathVariable Long id) {
        return service.cuenta(id);
    }

    @PostMapping("/{id}/movimientos")
    @ResponseStatus(HttpStatus.CREATED)
    public CuentaSocioResponse registrar(@PathVariable Long id, @Valid @RequestBody MovimientoSocioRequest request,
                                         Principal principal) {
        return service.registrarMovimiento(id, request, principal.getName());
    }

    @PostMapping("/movimientos/{id}/comprobante")
    public CuentaSocioResponse adjuntarComprobante(@PathVariable Long id, @RequestParam MultipartFile archivo, Principal principal) {
        return service.adjuntarComprobante(id, archivo, principal.getName());
    }

    @PostMapping("/movimientos/{id}/anular")
    public CuentaSocioResponse anular(@PathVariable Long id, @Valid @RequestBody AnularMovimientoSocioRequest request,
                                      Principal principal) {
        return service.anularMovimiento(id, request.motivo(), principal.getName());
    }
}
