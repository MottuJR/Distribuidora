package com.distribuidora.pedidos;

import com.distribuidora.catalogo.ProductoService;
import com.distribuidora.catalogo.dto.ActualizarProductoRequest;
import com.distribuidora.catalogo.dto.ProductoResponse;
import com.distribuidora.listas.ItemLista;
import com.distribuidora.listas.ListaService;
import com.distribuidora.listas.dto.FormatoRequest;
import com.distribuidora.listas.dto.ItemListaResponse;
import com.distribuidora.stock.StockService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Listas en PDF: cuántas unidades trae la caja y si el precio es por caja o por unidad. Se puede corregir
 * aunque el producto ya esté confirmado y en pedidos (en Confirmar lista o editando el producto): los
 * pedidos pendientes con ese producto se corrigen solos (mismos bultos, unidades y precio recalculados).
 */
@Service
public class CorreccionFormatoService {

    private final ListaService listaService;
    private final PedidoService pedidoService;
    private final ProductoService productoService;
    private final StockService stockService;

    public CorreccionFormatoService(ListaService listaService, PedidoService pedidoService, ProductoService productoService,
                                    StockService stockService) {
        this.stockService = stockService;
        this.listaService = listaService;
        this.pedidoService = pedidoService;
        this.productoService = productoService;
    }

    @Transactional
    public List<ItemListaResponse> confirmarFormato(Long listaId, FormatoRequest request, String emailUsuario) {
        Map<Long, String> antes = new HashMap<>();
        for (ItemLista i : listaService.itemsDe(listaId)) antes.put(i.getId(), formato(i));
        List<ItemListaResponse> respuesta = listaService.confirmarFormato(listaId, request, emailUsuario);
        Map<Long, ItemLista> items = new HashMap<>();
        for (ItemLista i : listaService.itemsDe(listaId)) items.put(i.getId(), i);
        for (FormatoRequest.Item r : request.items()) {
            ItemLista item = items.get(r.itemId());
            if (item != null && !formato(item).equals(antes.get(r.itemId()))) {
                pedidoService.corregirFormatoDeItem(item, emailUsuario);
            }
        }
        return respuesta;
    }

    /**
     * Edición desde Productos: si es de una lista en PDF vigente y cambian las unidades por caja o si el precio
     * es por caja, se corrige también la lista de la semana (costo) y los pedidos pendientes.
     */
    @Transactional
    public ProductoResponse actualizarProducto(Long productoId, ActualizarProductoRequest request, String emailUsuario) {
        java.math.BigDecimal costoAntes = productoService.obtener(productoId).getCostoUnitario();
        productoService.actualizar(productoId, request, emailUsuario);
        Optional<ItemLista> vigente = listaService.itemPdfVigente(productoId);
        if (vigente.isPresent()) {
            ItemLista item = vigente.get();
            boolean porCaja = request.precioPorBulto() != null ? request.precioPorBulto() : Boolean.TRUE.equals(item.getPrecioPorBulto());
            if (item.getUnidadesPorBulto() != request.unidadesPorBulto() || porCaja != Boolean.TRUE.equals(item.getPrecioPorBulto())) {
                confirmarFormato(item.getLista().getId(), new FormatoRequest(List.of(
                        new FormatoRequest.Item(item.getId(), request.unidadesPorBulto(), porCaja))), emailUsuario);
            }
        }
        // Costo corregido a mano (se compara al centavo: la pantalla muestra 2 decimales). Va después del formato,
        // que recalcula el costo desde el precio de la lista. El precio de venta se recalcula solo (costo + margen).
        if (request.costoUnitario() != null && (costoAntes == null || request.costoUnitario().setScale(2, java.math.RoundingMode.HALF_UP)
                .compareTo(costoAntes.setScale(2, java.math.RoundingMode.HALF_UP)) != 0)) {
            java.math.BigDecimal costo = request.costoUnitario().setScale(4, java.math.RoundingMode.HALF_UP);
            productoService.cambiarCosto(productoId, costo, emailUsuario);
            listaService.cambiarCostoVigente(productoId, costo);
            stockService.cambiarCosto(productoId, costo);
        }
        return productoService.detalle(productoId);
    }

    private static String formato(ItemLista i) {
        return i.getUnidadesPorBulto() + "|" + Boolean.TRUE.equals(i.getPrecioPorBulto());
    }
}
