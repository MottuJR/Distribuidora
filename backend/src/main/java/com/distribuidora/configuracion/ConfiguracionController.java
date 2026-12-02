package com.distribuidora.configuracion;

import com.distribuidora.configuracion.dto.ConfiguracionDto;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/configuracion")
public class ConfiguracionController {

    private final ConfiguracionService service;

    public ConfiguracionController(ConfiguracionService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO')")
    public ConfiguracionDto consultar() {
        return service.consultar();
    }

    @PutMapping
    @PreAuthorize("hasRole('DUENO')")
    public ConfiguracionDto actualizar(@Valid @RequestBody ConfiguracionDto dto, Principal principal) {
        return service.actualizar(dto, principal.getName());
    }
}
