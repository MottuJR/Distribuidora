package com.distribuidora.gastos;

import com.distribuidora.gastos.dto.AnularGastoRequest;
import com.distribuidora.gastos.dto.CategoriaGastoDto;
import com.distribuidora.gastos.dto.GastoRequest;
import com.distribuidora.gastos.dto.GastoResponse;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('DUENO')")
public class GastoController {

    private final GastoService gastoService;

    public GastoController(GastoService gastoService) {
        this.gastoService = gastoService;
    }

    @GetMapping("/gastos")
    public List<GastoResponse> buscar(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                      @RequestParam(required = false) Long categoriaId) {
        return gastoService.buscar(desde, hasta, categoriaId);
    }

    @PostMapping("/gastos")
    @ResponseStatus(HttpStatus.CREATED)
    public GastoResponse crear(@Valid @RequestBody GastoRequest request, Principal principal) {
        return gastoService.crear(request, principal.getName());
    }

    @PutMapping("/gastos/{id}")
    public GastoResponse actualizar(@PathVariable Long id, @Valid @RequestBody GastoRequest request, Principal principal) {
        return gastoService.actualizar(id, request, principal.getName());
    }

    @PostMapping("/gastos/{id}/comprobante")
    public GastoResponse adjuntarComprobante(@PathVariable Long id, @RequestParam MultipartFile archivo, Principal principal) {
        return gastoService.adjuntarComprobante(id, archivo, principal.getName());
    }

    @PostMapping("/gastos/{id}/anular")
    public GastoResponse anular(@PathVariable Long id, @Valid @RequestBody AnularGastoRequest request, Principal principal) {
        return gastoService.anular(id, request.motivo(), principal.getName());
    }

    @GetMapping("/categorias-gasto")
    public List<CategoriaGastoDto> categorias() {
        return gastoService.categorias();
    }

    @PostMapping("/categorias-gasto")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoriaGastoDto crearCategoria(@Valid @RequestBody CategoriaGastoDto dto, Principal principal) {
        return gastoService.crearCategoria(dto, principal.getName());
    }

    @PutMapping("/categorias-gasto/{id}")
    public CategoriaGastoDto actualizarCategoria(@PathVariable Long id, @Valid @RequestBody CategoriaGastoDto dto,
                                                 Principal principal) {
        return gastoService.actualizarCategoria(id, dto, principal.getName());
    }
}
