package com.distribuidora.cobros;

import com.distribuidora.cobros.dto.AnularCobroRequest;
import com.distribuidora.cobros.dto.CobroRequest;
import com.distribuidora.cobros.dto.CobroResponse;
import com.distribuidora.cobros.dto.CuentaCorrienteResponse;
import com.distribuidora.cobros.dto.SaldoClienteResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
public class CobroController {

    private final CobroService cobroService;
    private final CuentaCorrienteService cuentaCorrienteService;

    public CobroController(CobroService cobroService, CuentaCorrienteService cuentaCorrienteService) {
        this.cobroService = cobroService;
        this.cuentaCorrienteService = cuentaCorrienteService;
    }

    @GetMapping("/cobros")
    public List<CobroResponse> buscar(@RequestParam(required = false) Long clienteId,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                      Principal principal) {
        return cobroService.buscar(clienteId, desde, hasta, principal.getName());
    }

    @PostMapping("/cobros")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
    public CobroResponse registrar(@Valid @RequestBody CobroRequest request, Principal principal) {
        return cobroService.registrar(request, principal.getName());
    }

    @PostMapping("/cobros/{id}/anular")
    @PreAuthorize("hasRole('DUENO')")
    public CobroResponse anular(@PathVariable Long id, @Valid @RequestBody AnularCobroRequest request, Principal principal) {
        return cobroService.anular(id, request.motivo(), principal.getName());
    }

    @PostMapping("/cobros/{id}/medios/{medioId}/anular")
    @PreAuthorize("hasRole('DUENO')")
    public CobroResponse anularMedio(@PathVariable Long id, @PathVariable Long medioId, @Valid @RequestBody AnularCobroRequest request,
                                     Principal principal) {
        return cobroService.anularMedio(id, medioId, request.motivo(), principal.getName());
    }

    @PostMapping("/cobros/{id}/medios/{medioId}/comprobante")
    @PreAuthorize("hasAnyRole('DUENO', 'VENDEDOR')")
    public CobroResponse adjuntarComprobante(@PathVariable Long id, @PathVariable Long medioId,
                                             @RequestParam MultipartFile archivo, Principal principal) {
        return cobroService.adjuntarComprobante(id, medioId, archivo, principal.getName());
    }

    @GetMapping("/comprobantes/{id}")
    public ResponseEntity<byte[]> comprobante(@PathVariable Long id) {
        Comprobante c = cobroService.comprobante(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(c.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(c.getNombre(), StandardCharsets.UTF_8).build().toString())
                .body(c.getDatos());
    }

    @GetMapping("/cuenta-corriente")
    public List<SaldoClienteResponse> saldos() {
        return cuentaCorrienteService.saldos();
    }

    @GetMapping("/cuenta-corriente/{clienteId}")
    public CuentaCorrienteResponse deCliente(@PathVariable Long clienteId) {
        return cuentaCorrienteService.deCliente(clienteId);
    }
}
