package com.distribuidora.stock;

import com.distribuidora.catalogo.PrecioService;
import com.distribuidora.catalogo.PrecioVenta;
import com.distribuidora.catalogo.Producto;
import com.distribuidora.catalogo.ProductoService;
import com.distribuidora.configuracion.ConfiguracionService;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.listas.ListaService;
import com.distribuidora.listas.Oferta;
import com.distribuidora.stock.dto.AjusteStockRequest;
import com.distribuidora.stock.dto.MovimientoStockResponse;
import com.distribuidora.stock.dto.StockResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * Depósito propio: lo que sobra de las compras (se compran bultos enteros) y se vende aparte de la
 * lista semanal, solo hasta agotar lo que hay. Se vende al precio de la lista de la semana si el
 * producto viene en ella; si no, con el costo con que entró y el margen actual.
 */
@Service
public class StockService {

    private final StockRepository stockRepository;
    private final MovimientoStockRepository movimientoRepository;
    private final ProductoService productoService;
    private final ListaService listaService;
    private final PrecioService precioService;
    private final ConfiguracionService configuracionService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    public StockService(StockRepository stockRepository, MovimientoStockRepository movimientoRepository,
                        ProductoService productoService, ListaService listaService, PrecioService precioService,
                        ConfiguracionService configuracionService, UsuarioRepository usuarioRepository,
                        AuditoriaService auditoriaService) {
        this.stockRepository = stockRepository;
        this.movimientoRepository = movimientoRepository;
        this.productoService = productoService;
        this.listaService = listaService;
        this.precioService = precioService;
        this.configuracionService = configuracionService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
    }

    /** Todo el depósito (incluye los que quedaron en 0, para ver su historial). */
    @Transactional(readOnly = true)
    public List<StockResponse> listar(boolean incluirCostos) {
        return listar(incluirCostos, Map.of());
    }

    private List<StockResponse> listar(boolean incluirCostos, Map<Long, BigDecimal> margenesCliente) {
        List<Stock> todos = stockRepository.findTodos();
        Map<Long, Oferta> enLista = listaService.ofertasVigentesDeProductos(todos.stream().map(Stock::getProductoId).toList());
        BigDecimal margenGeneral = configuracionService.margenGeneral();
        return todos.stream().map(s -> response(s, enLista.get(s.getProductoId()), margenGeneral, incluirCostos, margenesCliente)).toList();
    }

    /** Para tomar pedidos: lo que se puede vender del depósito ahora. */
    @Transactional(readOnly = true)
    public List<StockResponse> disponibles(boolean incluirCostos, Map<Long, BigDecimal> margenesCliente) {
        return listar(incluirCostos, margenesCliente).stream().filter(s -> s.cantidad() > 0).toList();
    }

    @Transactional(readOnly = true)
    public List<MovimientoStockResponse> movimientos(Long productoId) {
        return movimientoRepository.findDeProducto(productoId).stream()
                .map(m -> new MovimientoStockResponse(m.getId(), m.getFecha(), m.getTipo(), m.getCantidad(), m.getSaldo(),
                        m.getCompraId(), m.getPedidoId(), m.getMotivo(),
                        m.getUsuario() != null ? m.getUsuario().getNombre() : null, m.getTipoAjuste()))
                .toList();
    }

    /** Precio y costo con que se vende hoy una unidad del depósito (para congelarlos en el pedido). */
    @Transactional(readOnly = true)
    public PrecioStock precioDeVenta(Long productoId, Map<Long, BigDecimal> margenesCliente) {
        Stock stock = stockRepository.findById(productoId)
                .orElseThrow(() -> new ValidacionNegocioException("Ese producto no está en el depósito"));
        Oferta oferta = listaService.ofertasVigentesDeProductos(List.of(productoId)).get(productoId);
        PrecioVenta precio = precio(stock, oferta, configuracionService.margenGeneral(), margenesCliente);
        return new PrecioStock(stock.getProducto(), stock.getPresentacion(), stock.getUnidadesPorBulto(),
                precio.precioUnitario(), stock.getCostoUnitario());
    }

    public record PrecioStock(Producto producto, String presentacion, int unidadesPorBulto, BigDecimal precioUnitario,
                              BigDecimal costoUnitario) {
    }

    /** Lo que sobró de una compra (bultos enteros menos lo pedido) entra al depósito. */
    @Transactional
    public void ingresarDeCompra(Producto producto, int unidades, BigDecimal costoUnitario, int unidadesPorBulto,
                                 String presentacion, Long compraId, String emailUsuario) {
        if (unidades <= 0) return;
        Stock stock = stockRepository.findParaMover(producto.getId())
                .orElseGet(() -> new Stock(producto, costoUnitario, unidadesPorBulto, presentacion));
        stock.actualizarDatos(costoUnitario, unidadesPorBulto, presentacion);
        mover(stock, unidades, TipoMovimientoStock.COMPRA, compraId, null, "Sobrante de la compra", emailUsuario);
    }

    /**
     * Para pedidos: delta negativo = el pedido se lleva unidades; positivo = las devuelve (se bajó la
     * cantidad, se quitó la línea o se canceló el pedido). No deja vender más de lo que hay.
     */
    @Transactional
    public void moverPorPedido(Long productoId, int delta, Long pedidoId, String emailUsuario) {
        if (delta == 0) return;
        Stock stock = stockRepository.findParaMover(productoId)
                .orElseThrow(() -> new ValidacionNegocioException("Ese producto no está en el depósito"));
        if (stock.getCantidad() + delta < 0) {
            throw new ValidacionNegocioException("De " + stock.getProducto().getNombre() + " quedan "
                    + stock.getCantidad() + " u. en el depósito");
        }
        mover(stock, delta, TipoMovimientoStock.PEDIDO, null, pedidoId,
                delta < 0 ? "Vendido en el pedido N° " + pedidoId : "Devuelto del pedido N° " + pedidoId, emailUsuario);
    }

    /**
     * Un empleado saca unidades del depósito (delta negativo) o se anula el consumo y vuelven (positivo).
     * Devuelve el producto y el costo unitario con que está en el depósito.
     */
    @Transactional
    public PrecioStock moverPorConsumo(Long productoId, int delta, Long consumoId, String motivo, String emailUsuario) {
        Stock stock = stockRepository.findParaMover(productoId)
                .orElseThrow(() -> new ValidacionNegocioException("Ese producto no está en el depósito"));
        if (stock.getCantidad() + delta < 0) {
            throw new ValidacionNegocioException("De " + stock.getProducto().getNombre() + " quedan "
                    + stock.getCantidad() + " u. en el depósito");
        }
        stock.mover(delta);
        stockRepository.save(stock);
        MovimientoStock movimiento = new MovimientoStock(stock.getProducto(), TipoMovimientoStock.CONSUMO, delta,
                stock.getCantidad(), null, null, motivo, usuario(emailUsuario));
        movimiento.setConsumoId(consumoId);
        movimientoRepository.save(movimiento);
        return new PrecioStock(stock.getProducto(), stock.getPresentacion(), stock.getUnidadesPorBulto(), null,
                stock.getCostoUnitario());
    }

    /**
     * Ajuste a mano (conteo, rotura, consumo, algo que ya estaba en el depósito). Si el producto
     * todavía no tiene stock, entra con los datos de su última lista.
     */
    @Transactional
    public StockResponse ajustar(Long productoId, AjusteStockRequest request, String emailUsuario, boolean incluirCostos) {
        if (request.cantidad() == 0) {
            throw new ValidacionNegocioException("La cantidad del ajuste no puede ser 0");
        }
        if (!request.tipo().admite(request.cantidad())) {
            throw new ValidacionNegocioException(request.cantidad() > 0
                    ? "Una pérdida o un faltante es algo que sale del depósito"
                    : "Un sobrante o mercadería que ya estaba es algo que entra al depósito");
        }
        Stock stock = stockRepository.findParaMover(productoId).orElse(null);
        if (stock == null) {
            if (request.cantidad() < 0) {
                throw new ValidacionNegocioException("Ese producto no tiene stock");
            }
            Producto producto = productoService.obtener(productoId);
            if (producto.getCostoUnitario() == null) {
                throw new ValidacionNegocioException(producto.getNombre() + " no tiene costo cargado");
            }
            stock = new Stock(producto, producto.getCostoUnitario(), producto.getUnidadesPorBulto(), producto.getPresentacion());
        }
        if (stock.getCantidad() + request.cantidad() < 0) {
            throw new ValidacionNegocioException("No se pueden sacar " + (-request.cantidad()) + " u.: hay "
                    + stock.getCantidad());
        }
        MovimientoStock movimiento = mover(stock, request.cantidad(), TipoMovimientoStock.AJUSTE, null, null,
                request.motivo().trim(), emailUsuario);
        movimiento.datosDeAjuste(request.tipo(), stock.getCostoUnitario());
        movimientoRepository.save(movimiento);
        auditoriaService.registrar(emailUsuario, "Stock", productoId, AccionAuditoria.ACTUALIZAR,
                "Ajuste de " + stock.getProducto().getNombre() + ": " + (request.cantidad() > 0 ? "+" : "")
                        + request.cantidad() + " u., " + request.tipo().etiqueta()
                        + " (" + request.motivo().trim() + ")");
        Oferta oferta = listaService.ofertasVigentesDeProductos(List.of(productoId)).get(productoId);
        return response(stock, oferta, configuracionService.margenGeneral(), incluirCostos, Map.of());
    }

    private MovimientoStock mover(Stock stock, int delta, TipoMovimientoStock tipo, Long compraId, Long pedidoId, String motivo,
                                  String emailUsuario) {
        stock.mover(delta);
        stockRepository.save(stock);
        return movimientoRepository.save(new MovimientoStock(stock.getProducto(), tipo, delta, stock.getCantidad(), compraId,
                pedidoId, motivo, usuario(emailUsuario)));
    }

    private StockResponse response(Stock s, Oferta oferta, BigDecimal margenGeneral, boolean incluirCostos,
                                   Map<Long, BigDecimal> margenesCliente) {
        Producto p = s.getProducto();
        PrecioVenta precio = precio(s, oferta, margenGeneral, margenesCliente);
        BigDecimal valor = s.getCostoUnitario().multiply(BigDecimal.valueOf(s.getCantidad())).setScale(2, RoundingMode.HALF_UP);
        return new StockResponse(p.getId(), p.getCodigoBarras(), p.getNombre(), s.getPresentacion(),
                p.getProveedor().getNombre(), s.getUnidadesPorBulto(), s.getCantidad(),
                incluirCostos ? s.getCostoUnitario() : null, incluirCostos ? valor : null,
                precio.precioUnitario(), precio.precioBulto(), oferta != null, s.getUpdatedAt());
    }

    /** Si viene en la lista de la semana, ese precio; si no, el costo con que entró más el margen actual. */
    private PrecioVenta precio(Stock s, Oferta oferta, BigDecimal margenGeneral, Map<Long, BigDecimal> margenesCliente) {
        if (oferta != null) {
            return precioService.calcular(s.getProducto(), oferta.item().getCostoUnitario(), s.getUnidadesPorBulto(), margenGeneral,
                    margenesCliente);
        }
        return precioService.calcular(s.getProducto(), s.getCostoUnitario(), s.getUnidadesPorBulto(), margenGeneral, margenesCliente);
    }

    private Usuario usuario(String email) {
        return email == null ? null : usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }
}
