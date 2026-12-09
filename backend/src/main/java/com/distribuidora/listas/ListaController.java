package com.distribuidora.listas;

import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.listas.dto.FormatoRequest;
import com.distribuidora.listas.dto.HistorialCostoResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import com.distribuidora.listas.dto.ItemListaResponse;
import com.distribuidora.listas.dto.ListaResponse;
import com.distribuidora.listas.dto.ResultadoImportacion;
import com.distribuidora.listas.dto.VistaPreviaLista;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('DUENO')")
public class ListaController {

    private final ListaService listaService;
    private final com.distribuidora.pedidos.CorreccionFormatoService correccionFormatoService;
    private final com.distribuidora.clientes.MargenClienteService margenClienteService;

    public ListaController(ListaService listaService, com.distribuidora.clientes.MargenClienteService margenClienteService,
                           com.distribuidora.pedidos.CorreccionFormatoService correccionFormatoService) {
        this.correccionFormatoService = correccionFormatoService;
        this.margenClienteService = margenClienteService;
        this.listaService = listaService;
    }

    @PostMapping("/listas/previsualizar")
    public VistaPreviaLista previsualizar(@RequestParam Long proveedorId, @RequestParam MultipartFile archivo) {
        abrir(archivo);
        try {
            return listaService.previsualizar(proveedorId, archivo.getBytes());
        } catch (IOException e) {
            throw new ValidacionNegocioException("No se pudo leer el archivo");
        }
    }

    @PostMapping("/listas")
    public ResultadoImportacion confirmar(@RequestParam Long proveedorId, @RequestParam MultipartFile archivo,
                                          Principal principal) {
        abrir(archivo); // valida que no esté vacío
        try {
            return listaService.confirmar(proveedorId, archivo.getBytes(), archivo.getOriginalFilename(),
                    archivo.getContentType(), principal.getName());
        } catch (IOException e) {
            throw new ValidacionNegocioException("No se pudo leer el archivo");
        }
    }

    @GetMapping("/listas")
    public List<ListaResponse> listar() {
        return listaService.listar();
    }

    @GetMapping("/listas/{id}/items")
    public List<ItemListaResponse> items(@PathVariable Long id) {
        return listaService.items(id);
    }

    /** Listas en PDF: unidades por bulto y si el precio es por caja, por producto. */
    @PutMapping("/listas/{id}/formato")
    public List<ItemListaResponse> confirmarFormato(@PathVariable Long id, @Valid @RequestBody FormatoRequest request,
                                                    Principal principal) {
        return correccionFormatoService.confirmarFormato(id, request, principal.getName());
    }

    @PostMapping("/listas/{id}/retirar")
    public ListaResponse retirar(@PathVariable Long id, Principal principal) {
        return listaService.retirar(id, principal.getName());
    }

    @GetMapping("/semana")
    @PreAuthorize("hasAnyRole('DUENO', 'DEPOSITO', 'VENDEDOR')")
    public List<ItemListaResponse> catalogoDeLaSemana(@RequestParam(required = false) Long clienteId, Authentication auth) {
        boolean veCostos = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_DUENO"));
        // Con cliente: los precios con sus márgenes especiales por proveedor.
        return listaService.catalogoDeLaSemana(veCostos, margenClienteService.margenesDe(clienteId));
    }

    @GetMapping("/productos/{id}/historial-costos")
    public List<HistorialCostoResponse> historialCostos(@PathVariable Long id) {
        return listaService.historialDeProducto(id);
    }

    private static InputStream abrir(MultipartFile archivo) {
        if (archivo.isEmpty()) {
            throw new ValidacionNegocioException("El archivo está vacío");
        }
        try {
            return archivo.getInputStream();
        } catch (IOException e) {
            throw new ValidacionNegocioException("No se pudo leer el archivo");
        }
    }
}
