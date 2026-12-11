package com.distribuidora.compras;

import com.distribuidora.compras.dto.BultosRequest;
import com.distribuidora.compras.dto.NuevaCompraDepositoRequest;
import com.distribuidora.compras.dto.ProductoDepositoRequest;
import com.distribuidora.compras.dto.CompraResponse;
import com.distribuidora.compras.dto.FaltanteRequest;
import com.distribuidora.compras.dto.RecepcionRequest;
import com.distribuidora.core.exception.ValidacionNegocioException;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/compras")
@PreAuthorize("hasRole('DUENO')")
public class CompraController {

    private final CompraService compraService;
    private final NotaCreditoProveedorService notaCreditoService;

    public CompraController(CompraService compraService, NotaCreditoProveedorService notaCreditoService) {
        this.compraService = compraService;
        this.notaCreditoService = notaCreditoService;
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

    @PostMapping("/deposito")
    public CompraResponse nuevaParaDeposito(@Valid @RequestBody NuevaCompraDepositoRequest request, Principal principal) {
        return compraService.nuevaParaDeposito(request.proveedorId(), principal.getName());
    }

    @PutMapping("/{id}/deposito/productos")
    public CompraResponse guardarProductoDeposito(@PathVariable Long id, @Valid @RequestBody ProductoDepositoRequest request,
                                                  Principal principal) {
        return compraService.guardarProductoDeposito(id, request, principal.getName());
    }

    @DeleteMapping("/{id}/deposito/productos/{itemListaId}")
    public CompraResponse quitarProductoDeposito(@PathVariable Long id, @PathVariable Long itemListaId, Principal principal) {
        return compraService.quitarProductoDeposito(id, itemListaId, principal.getName());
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

    // ---------------------------------------------------------------- Recepción de la mercadería

    @PostMapping(value = "/{id}/recepcion/remito", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CompraResponse cargarRemito(@PathVariable Long id, @RequestParam("archivo") MultipartFile archivo,
                                       Principal principal) throws IOException {
        if (archivo.isEmpty()) throw new ValidacionNegocioException("El archivo está vacío");
        return compraService.cargarRemito(id, archivo.getOriginalFilename(), archivo.getBytes(), principal.getName());
    }

    @PostMapping("/{id}/recepcion/a-mano")
    public CompraResponse recibirAMano(@PathVariable Long id, Principal principal) {
        return compraService.recibirAMano(id, principal.getName());
    }

    @PostMapping("/{id}/recepcion/productos")
    public CompraResponse agregarRecibido(@PathVariable Long id,
                                          @Valid @RequestBody com.distribuidora.compras.dto.RecibidoAManoRequest request,
                                          Principal principal) {
        return compraService.agregarRecibido(id, request, principal.getName());
    }

    @PostMapping("/{id}/recepcion/sin-producto/{renglonId}")
    public CompraResponse recibirSinProducto(@PathVariable Long id, @PathVariable Long renglonId,
                                             @RequestBody com.distribuidora.compras.dto.RecibirSinProductoRequest request,
                                             Principal principal) {
        return compraService.recibirSinProducto(id, renglonId, request.productoId(), principal.getName());
    }

    @PostMapping("/{id}/recepcion/reabrir")
    public CompraResponse reabrirRecepcion(@PathVariable Long id, Principal principal) {
        return compraService.reabrirRecepcion(id, principal.getName());
    }

    @PutMapping("/{id}/recepcion/cobrado-sin-mandar/{itemListaId}")
    public CompraResponse cobradoSinMandar(@PathVariable Long id, @PathVariable Long itemListaId,
                                           @RequestParam int unidades, Principal principal) {
        return compraService.marcarCobradoSinMandar(id, itemListaId, unidades, principal.getName());
    }

    @PostMapping("/{id}/notas-credito/{notaId}")
    public CompraResponse aplicarNotaCredito(@PathVariable Long id, @PathVariable Long notaId, Principal principal) {
        notaCreditoService.aplicar(id, notaId, principal.getName());
        return compraService.detalle(id);
    }

    @DeleteMapping("/{id}/notas-credito/{notaId}")
    public CompraResponse desaplicarNotaCredito(@PathVariable Long id, @PathVariable Long notaId, Principal principal) {
        notaCreditoService.desaplicar(id, notaId, principal.getName());
        return compraService.detalle(id);
    }

    /** Notas de crédito de proveedores que falta aplicar (lo que nos deben). */
    @GetMapping("/notas-credito/pendientes")
    public java.util.List<com.distribuidora.compras.dto.NotaCreditoProveedorResponse> notasCreditoPendientes() {
        return notaCreditoService.pendientes();
    }

    @PutMapping("/{id}/recepcion")
    public CompraResponse actualizarRecepcion(@PathVariable Long id, @Valid @RequestBody RecepcionRequest request,
                                              Principal principal) {
        return compraService.actualizarRecepcion(id, request, principal.getName());
    }

    @PostMapping("/{id}/recepcion/faltantes")
    public CompraResponse sacarFaltante(@PathVariable Long id, @Valid @RequestBody FaltanteRequest request, Principal principal) {
        return compraService.sacarFaltante(id, request, principal.getName());
    }

    @DeleteMapping("/{id}/recepcion/faltantes/{faltanteId}")
    public CompraResponse devolverFaltante(@PathVariable Long id, @PathVariable Long faltanteId, Principal principal) {
        return compraService.devolverFaltante(id, faltanteId, principal.getName());
    }

    @PostMapping("/{id}/recepcion/deshacer")
    public CompraResponse deshacerRecepcion(@PathVariable Long id, Principal principal) {
        return compraService.deshacerRecepcion(id, principal.getName());
    }

    @PostMapping("/{id}/recepcion/cerrar")
    public CompraResponse cerrarRecepcion(@PathVariable Long id, Principal principal) {
        return compraService.cerrarRecepcion(id, principal.getName());
    }

    @GetMapping("/{id}/remito")
    public ResponseEntity<byte[]> remito(@PathVariable Long id) {
        CompraService.ArchivoCompra archivo = compraService.remito(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(archivo.nombre(), StandardCharsets.UTF_8).build().toString())
                .body(archivo.contenido());
    }
}
