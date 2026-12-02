package com.distribuidora.compras;

import com.distribuidora.compras.dto.BultosRequest;
import com.distribuidora.compras.dto.CompraResponse;
import com.distribuidora.compras.dto.ListaSemanaResponse;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/compras")
@PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO')")
public class CompraController {

    private final CompraService compraService;

    public CompraController(CompraService compraService) {
        this.compraService = compraService;
    }

    /** Por proveedor: lista vigente, si se cerraron los pedidos y su compra. */
    @GetMapping("/semana")
    public List<ListaSemanaResponse> semana() {
        return compraService.semana();
    }

    @GetMapping
    public List<CompraResponse> historial() {
        return compraService.historial();
    }

    @PostMapping("/cerrar/{listaId}")
    public CompraResponse cerrar(@PathVariable Long listaId, Principal principal) {
        return compraService.cerrar(listaId, principal.getName());
    }

    @GetMapping("/{id}")
    public CompraResponse detalle(@PathVariable Long id) {
        return compraService.detalle(id);
    }

    @PutMapping("/{id}/bultos")
    public CompraResponse actualizarBultos(@PathVariable Long id, @Valid @RequestBody BultosRequest request, Principal principal) {
        return compraService.actualizarBultos(id, request, principal.getName());
    }

    @PostMapping("/{id}/confirmar")
    public CompraResponse confirmar(@PathVariable Long id, Principal principal) {
        return compraService.confirmar(id, principal.getName());
    }

    /** Descarta la compra en borrador y vuelve a abrir la toma de pedidos de esa lista. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> reabrir(@PathVariable Long id, Principal principal) {
        compraService.reabrir(id, principal.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/excel")
    public ResponseEntity<byte[]> excel(@PathVariable Long id) {
        CompraService.ArchivoCompra archivo = compraService.excel(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(archivo.nombre(), StandardCharsets.UTF_8).build().toString())
                .body(archivo.contenido());
    }
}
