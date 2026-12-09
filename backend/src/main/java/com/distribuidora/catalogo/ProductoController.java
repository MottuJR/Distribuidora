package com.distribuidora.catalogo;

import com.distribuidora.catalogo.dto.CrearProductoRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.distribuidora.catalogo.dto.ActualizarProductoRequest;
import com.distribuidora.catalogo.dto.ProductoResponse;
import com.distribuidora.catalogo.dto.RevisarLoteRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/productos")
@PreAuthorize("hasRole('DUENO')")
public class ProductoController {

    private final ProductoService productoService;
    private final com.distribuidora.pedidos.CorreccionFormatoService correccionFormatoService;

    public ProductoController(ProductoService productoService,
                              com.distribuidora.pedidos.CorreccionFormatoService correccionFormatoService) {
        this.correccionFormatoService = correccionFormatoService;
        this.productoService = productoService;
    }

    @GetMapping
    public List<ProductoResponse> buscar(@RequestParam(required = false) Long proveedorId,
                                         @RequestParam(required = false) Long categoriaId,
                                         @RequestParam(defaultValue = "false") boolean sinCategoria,
                                         @RequestParam(required = false) EstadoRevision estado,
                                         @RequestParam(required = false) String rubro,
                                         @RequestParam(required = false) String q) {
        return productoService.buscar(proveedorId, categoriaId, sinCategoria, estado, rubro, q);
    }

    @GetMapping("/a-revisar/cantidad")
    public Map<String, Long> cantidadARevisar() {
        return Map.of("cantidad", productoService.contarARevisar());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductoResponse crear(@Valid @RequestBody CrearProductoRequest request, Principal principal) {
        return productoService.crear(request, principal.getName());
    }

    @PutMapping("/{id}")
    public ProductoResponse actualizar(@PathVariable Long id, @Valid @RequestBody ActualizarProductoRequest request,
                                       Principal principal) {
        return correccionFormatoService.actualizarProducto(id, request, principal.getName());
    }

    @PostMapping("/{id}/aceptar-nombre-proveedor")
    public ProductoResponse aceptarNombreProveedor(@PathVariable Long id, Principal principal) {
        return productoService.aceptarNombreProveedor(id, principal.getName());
    }

    @PostMapping("/revisar-lote")
    public Map<String, Integer> revisarLote(@Valid @RequestBody RevisarLoteRequest request, Principal principal) {
        return Map.of("actualizados", productoService.revisarLote(request, principal.getName()));
    }
}
