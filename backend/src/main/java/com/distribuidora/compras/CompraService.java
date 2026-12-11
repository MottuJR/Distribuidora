package com.distribuidora.compras;

import com.distribuidora.catalogo.Producto;
import com.distribuidora.catalogo.ProductoService;
import com.distribuidora.compras.dto.BultosRequest;
import com.distribuidora.compras.dto.ProductoDepositoRequest;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.proveedores.Proveedor;
import com.distribuidora.proveedores.ProveedorService;
import com.distribuidora.compras.dto.CompraResponse;
import com.distribuidora.compras.dto.FaltanteRequest;
import com.distribuidora.compras.dto.RecepcionRequest;
import com.distribuidora.compras.dto.ItemCompraResponse;
import com.distribuidora.compras.dto.ListaSemanaResponse;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.listas.EstadoLista;
import com.distribuidora.listas.ItemLista;
import com.distribuidora.listas.ListaProveedor;
import com.distribuidora.listas.ListaService;
import com.distribuidora.pedidos.PedidoService;
import com.distribuidora.pedidos.dto.BultoConsolidado;
import com.distribuidora.pedidos.dto.LineaDeItem;
import com.distribuidora.stock.StockService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Cierre de la toma de pedidos y compra al proveedor.
 *
 * <p>Al cerrar los pedidos de una lista se arma la compra con los bultos sugeridos (lo pedido por
 * todos los clientes, redondeado hacia arriba al bulto). El dueño ajusta los bultos producto por
 * producto: comprar de más deja sobrante (va a stock); comprar de menos deja faltante (hay que
 * bajar pedidos, y se muestra cuáles). Lo pedido se recalcula siempre desde los pedidos.
 */
@Service
public class CompraService {

    private final CompraRepository compraRepository;
    private final ListaService listaService;
    private final PedidoService pedidoService;
    private final ExcelCompra excelCompra;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final StockService stockService;
    private final RemitoPdf remitoPdf;
    private final RemitoCompraRepository remitoRepository;
    private final RemitoSinProductoRepository sinProductoRepository;
    private final ProductoService productoService;
    private final ProveedorService proveedorService;
    private final NotaCreditoProveedorService notaCreditoService;

    public CompraService(ProductoService productoService, ProveedorService proveedorService, CompraRepository compraRepository, ListaService listaService, PedidoService pedidoService,
                         ExcelCompra excelCompra, UsuarioRepository usuarioRepository, AuditoriaService auditoriaService,
                         StockService stockService, RemitoPdf remitoPdf, RemitoCompraRepository remitoRepository,
                         RemitoSinProductoRepository sinProductoRepository, NotaCreditoProveedorService notaCreditoService) {
        this.notaCreditoService = notaCreditoService;
        this.productoService = productoService;
        this.proveedorService = proveedorService;
        this.remitoPdf = remitoPdf;
        this.remitoRepository = remitoRepository;
        this.sinProductoRepository = sinProductoRepository;
        this.compraRepository = compraRepository;
        this.listaService = listaService;
        this.pedidoService = pedidoService;
        this.excelCompra = excelCompra;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
        this.stockService = stockService;
    }

    /** Un renglón por proveedor con lista vigente. */
    @Transactional(readOnly = true)
    public List<ListaSemanaResponse> semana() {
        Map<Long, BultoConsolidado> pedidos = consolidado();
        List<ListaSemanaResponse> res = new ArrayList<>();
        for (ListaProveedor lista : listaService.vigentes()) {
            long productos = 0, unidades = 0;
            for (ItemLista item : listaService.itemsDe(lista.getId())) {
                BultoConsolidado b = pedidos.get(item.getId());
                if (b != null) {
                    productos++;
                    unidades += b.unidadesPedidas();
                }
            }
            var compra = compraRepository.findByListaId(lista.getId());
            res.add(new ListaSemanaResponse(lista.getProveedor().getId(), lista.getProveedor().getNombre(), lista.getId(),
                    lista.getFechaCarga(), lista.isPedidosCerrados(), lista.getFechaCierre(), productos, unidades,
                    compra.map(Compra::getId).orElse(null), compra.map(Compra::getEstado).orElse(null)));
        }
        res.sort(Comparator.comparing(ListaSemanaResponse::proveedorNombre));
        return res;
    }

    @Transactional(readOnly = true)
    public List<CompraResponse> historial() {
        return compraRepository.findAllConProveedor().stream()
                .map(c -> new CompraResponse(c.getId(), c.getProveedor().getId(), c.getProveedor().getNombre(),
                        c.getLista().getId(), c.getEstado(), c.getFecha(),
                        c.getUsuario() != null ? c.getUsuario().getNombre() : null, c.getFechaConfirmada(), false,
                        c.getItems().stream().mapToLong(ItemCompra::getBultos).sum(), null, 0, 0, List.of(), c.getFechaRecibida(),
                        c.getRemitoNumero(), c.getRemitoTotal(), false, false, null, 0, List.of(), List.of(), c.getProveedor().isVendeSuelto(),
                        esDeposito(c), null, List.of(), List.of(), null))
                .toList();
    }

    /** Cierra la toma de pedidos de la lista y arma la compra con los bultos sugeridos. */
    @Transactional
    public CompraResponse cerrar(Long listaId, String emailUsuario) {
        ListaProveedor lista = listaService.lista(listaId);
        if (lista.getEstado() != EstadoLista.VIGENTE) {
            throw new ValidacionNegocioException("La lista ya no está vigente");
        }
        if (lista.isPedidosCerrados() || compraRepository.findByListaId(listaId).isPresent()) {
            throw new ConflictoException("La toma de pedidos de " + lista.getProveedor().getNombre() + " ya está cerrada");
        }
        lista.cerrarPedidos();
        Compra compra = new Compra(lista, usuarioRepository.findByEmail(emailUsuario).orElse(null));
        Map<Long, BultoConsolidado> pedidos = consolidado();
        for (ItemLista item : listaService.itemsDe(listaId)) {
            BultoConsolidado b = pedidos.get(item.getId());
            if (b != null && b.unidadesPedidas() > 0) {
                compra.getItems().add(sugerido(compra, item, b.unidadesPedidas()));
            }
        }
        compra = compraRepository.save(compra);
        auditoriaService.registrar(emailUsuario, "Compra", compra.getId(), AccionAuditoria.CREAR,
                "Cierre de pedidos de " + lista.getProveedor().getNombre() + ": " + compra.getItems().size() + " productos");
        return detalle(compra);
    }

    // ---------------------------------------------------------------- Compra para el depósito

    /**
     * Compra al proveedor de productos que no vienen en la lista de la semana (o para tener stock): se
     * cargan a mano y, al recibirlos, entran todos al depósito. Sigue el mismo camino que las otras compras.
     */
    @Transactional
    public CompraResponse nuevaParaDeposito(Long proveedorId, String emailUsuario) {
        Proveedor proveedor = proveedorService.obtener(proveedorId);
        Usuario usuario = usuarioRepository.findByEmail(emailUsuario).orElse(null);
        Compra compra = compraRepository.save(new Compra(listaService.nuevaParaDeposito(proveedor, usuario), usuario));
        auditoriaService.registrar(emailUsuario, "Compra", compra.getId(), AccionAuditoria.CREAR,
                "Compra para el depósito a " + proveedor.getNombre());
        return detalle(compra);
    }

    /** Agrega un producto a la compra para el depósito, o le cambia bultos, unidades y costo. */
    @Transactional
    public CompraResponse guardarProductoDeposito(Long compraId, ProductoDepositoRequest request, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirBorrador(compra);
        exigirDeposito(compra);
        Producto producto = productoService.obtener(request.productoId());
        if (!producto.getProveedor().getId().equals(compra.getProveedor().getId())) {
            throw new ValidacionNegocioException(producto.getNombre() + " no es de " + compra.getProveedor().getNombre());
        }
        int sueltas = request.unidades() != null ? request.unidades() : 0;
        if (sueltas > 0 && !compra.getProveedor().isVendeSuelto()) {
            throw new ValidacionNegocioException(compra.getProveedor().getNombre()
                    + " vende por bulto cerrado: no se pueden comprar unidades sueltas");
        }
        if (request.bultos() == 0 && sueltas == 0) {
            throw new ValidacionNegocioException("Poné cuántos bultos" + (compra.getProveedor().isVendeSuelto() ? " o unidades" : "") + " comprar");
        }
        BigDecimal costo = request.costoUnitario() != null
                ? request.costoUnitario().setScale(4, RoundingMode.HALF_UP) : producto.getCostoUnitario();
        ItemLista item = listaService.itemDeposito(compra.getLista(), producto, costo);
        ItemCompra ic = compra.getItems().stream().filter(i -> i.getItemLista().getId().equals(item.getId())).findFirst()
                .orElseGet(() -> {
                    ItemCompra nuevo = new ItemCompra(compra, item, 0);
                    compra.getItems().add(nuevo);
                    return nuevo;
                });
        ic.setBultos(request.bultos());
        ic.setUnidadesSueltas(sueltas);
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                producto.getNombre() + ": " + request.bultos() + " bultos" + (sueltas > 0 ? " + " + sueltas + " u." : "")
                        + " a $" + costo.setScale(2, RoundingMode.HALF_UP) + " c/u");
        return detalle(compra);
    }

    @Transactional
    public CompraResponse quitarProductoDeposito(Long compraId, Long itemListaId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirBorrador(compra);
        exigirDeposito(compra);
        ItemCompra ic = compra.getItems().stream().filter(i -> i.getItemLista().getId().equals(itemListaId)).findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Ese producto no es de esta compra"));
        compra.getItems().remove(ic);
        compraRepository.flush();
        listaService.borrarItem(ic.getItemLista());
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                ic.getItemLista().getProducto().getNombre() + " sacado de la compra");
        return detalle(compra);
    }

    static boolean esDeposito(Compra compra) {
        return compra.getLista().getEstado() == EstadoLista.DEPOSITO;
    }

    private static void exigirDeposito(Compra compra) {
        if (!esDeposito(compra)) {
            throw new ConflictoException("Solo en las compras para el depósito se cargan productos a mano");
        }
    }

    @Transactional(readOnly = true)
    public CompraResponse detalle(Long compraId) {
        return detalle(obtener(compraId));
    }

    /** Cambia los bultos a comprar. Un producto que no estaba se agrega (ej.: para tener stock). */
    @Transactional
    public CompraResponse actualizarBultos(Long compraId, BultosRequest request, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirBorrador(compra);
        Map<Long, ItemCompra> existentes = compra.getItems().stream()
                .collect(Collectors.toMap(i -> i.getItemLista().getId(), Function.identity()));
        Map<Long, ItemLista> deLaLista = null;
        for (BultosRequest.Item r : request.items()) {
            ItemCompra item = existentes.get(r.itemListaId());
            int sueltas = r.unidades() != null ? r.unidades() : 0;
            if (sueltas > 0 && !compra.getProveedor().isVendeSuelto()) {
                throw new ValidacionNegocioException(compra.getProveedor().getNombre()
                        + " vende por bulto cerrado: no se pueden comprar unidades sueltas");
            }
            if (item != null) {
                item.setBultos(r.bultos());
                item.setUnidadesSueltas(sueltas);
                continue;
            }
            if (deLaLista == null) {
                deLaLista = listaService.itemsDe(compra.getLista().getId()).stream()
                        .collect(Collectors.toMap(ItemLista::getId, Function.identity()));
            }
            ItemLista itemLista = deLaLista.get(r.itemListaId());
            if (itemLista == null) {
                throw new ValidacionNegocioException("El producto " + r.itemListaId() + " no es de la lista de esta compra");
            }
            ItemCompra nuevo = new ItemCompra(compra, itemLista, r.bultos());
            nuevo.setUnidadesSueltas(sueltas);
            compra.getItems().add(nuevo);
        }
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                request.items().size() + " productos ajustados");
        return detalle(compra);
    }

    @Transactional
    public CompraResponse confirmar(Long compraId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirBorrador(compra);
        if (esDeposito(compra) && compra.getItems().stream().noneMatch(i -> i.unidadesCompradas() > 0)) {
            throw new ValidacionNegocioException("Agregá al menos un producto a la compra");
        }
        compra.confirmar();
        // El sobrante entra al depósito cuando llega la mercadería (recepción), no ahora.
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Compra a " + compra.getProveedor().getNombre() + " confirmada");
        return detalle(compra);
    }

    /** Vuelve a abrir la toma de pedidos (descarta la compra en borrador). */
    @Transactional
    public void reabrir(Long compraId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirBorrador(compra);
        if (esDeposito(compra)) {
            ListaProveedor lista = compra.getLista();
            compraRepository.delete(compra);
            compraRepository.flush();
            listaService.borrarListaDeposito(lista);
            auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                    "Compra para el depósito a " + lista.getProveedor().getNombre() + " descartada");
            return;
        }
        compra.getLista().reabrirPedidos();
        compraRepository.delete(compra);
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Se reabrió la toma de pedidos de " + compra.getProveedor().getNombre());
    }

    public record ArchivoCompra(String nombre, byte[] contenido) {
    }

    @Transactional(readOnly = true)
    public ArchivoCompra excel(Long compraId) {
        Compra compra = obtener(compraId);
        String fecha = LocalDate.now(ZoneId.systemDefault()).toString();
        if (listaService.archivo(compra.getLista().getId()).isEmpty() || compra.getProveedor().isVendeSuelto()) {
            // Sin Excel original (lista en PDF, como Baggio) o se compran unidades sueltas: planilla con bultos y unidades.
            if (compra.getItems().stream().noneMatch(i -> i.unidadesCompradas() > 0)) {
                throw new ValidacionNegocioException("La compra no tiene nada para pedir");
            }
            return new ArchivoCompra("Pedido " + compra.getProveedor().getNombre() + " " + fecha + ".xlsx",
                    excelCompra.planilla(compra.getProveedor().getNombre(), compra.getItems()));
        }
        Map<String, Integer> bultosPorCodigo = new HashMap<>();
        for (ItemCompra i : compra.getItems()) {
            if (i.getBultos() > 0) {
                bultosPorCodigo.put(i.getItemLista().getProducto().getCodigoBarras(), i.getBultos());
            }
        }
        if (bultosPorCodigo.isEmpty()) {
            throw new ValidacionNegocioException("La compra no tiene bultos para pedir");
        }
        ExcelCompra.Resultado r = excelCompra.generar(listaService.archivo(compra.getLista().getId()), bultosPorCodigo,
                listaService.itemsDe(compra.getLista().getId()));
        return new ArchivoCompra("Pedido " + compra.getProveedor().getNombre() + " " + fecha + ".xlsx", r.contenido());
    }

    private CompraResponse detalle(Compra compra) {
        boolean vendeSuelto = compra.getProveedor().isVendeSuelto();
        Map<Long, List<LineaDeItem>> lineas = lineas(compra);

        List<ItemCompraResponse> items = new ArrayList<>();
        long totalBultos = 0, sobrante = 0, faltante = 0, pendientes = 0;
        boolean recepcion = false;
        BigDecimal totalCosto = BigDecimal.ZERO, totalRecibido = BigDecimal.ZERO, cobradoSinMandar = BigDecimal.ZERO;
        for (ItemCompra ic : compra.getItems()) {
            ItemLista item = ic.getItemLista();
            int porBulto = item.getUnidadesPorBulto();
            long pedidas = pedidas(lineas, item.getId());
            long compradas = ic.unidadesCompradas();
            long diferencia = compradas - pedidas;
            BigDecimal costo = item.getCostoUnitario().multiply(BigDecimal.valueOf(compradas)).setScale(2, RoundingMode.HALF_UP);
            totalBultos += ic.getBultos();
            totalCosto = totalCosto.add(costo);
            if (diferencia > 0) sobrante += diferencia;
            if (diferencia < 0) faltante -= diferencia;
            Recepcion r = recepcion(ic, pedidas);
            if (ic.getUnidadesRecibidas() != null) {
                recepcion = true;
                if (r.falta() > 0 || (r.extra() > 0 && ic.getDestinoExtra() == null)) pendientes++;
                totalRecibido = totalRecibido.add(ic.costoReal().multiply(BigDecimal.valueOf(r.pagadas())));
                cobradoSinMandar = cobradoSinMandar.add(ic.costoReal().multiply(BigDecimal.valueOf(ic.getCobradoSinMandar())));
            }
            items.add(new ItemCompraResponse(item.getId(), item.getProducto().getCodigoBarras(), item.getProducto().getNombre(),
                    item.getPresentacion(), item.getRubro(), porBulto, pedidas,
                    vendeSuelto ? pedidas / porBulto : sugeridos(pedidas, porBulto), ic.getBultos(),
                    compradas, diferencia, item.getCostoUnitario(), costo, lineas.getOrDefault(item.getId(), List.of()),
                    ic.getUnidadesRecibidas(), ic.getCostoRemito(), ic.getDestinoExtra(), r.falta(), r.extra(), r.aStock(),
                    ic.getUnidadesSueltas(), vendeSuelto ? pedidas % porBulto : 0, item.getProducto().getId(), ic.getCobradoSinMandar()));
        }
        items.sort(Comparator.comparing(ItemCompraResponse::nombre));
        List<com.distribuidora.compras.dto.NotaCreditoProveedorResponse> aplicadas = notaCreditoService.aplicadasEn(compra.getId());
        List<com.distribuidora.compras.dto.NotaCreditoProveedorResponse> disponibles = compra.getEstado() == EstadoCompra.BORRADOR
                ? List.of() : notaCreditoService.disponiblesPara(compra);
        // Lo que se le paga: lo que facturó en el remito; sin remito, lo recibido más lo que cobró y no mandó (eso vuelve
        // con la nota de crédito en otra compra); sin recepción, lo estimado.
        BigDecimal base = compra.getRemitoTotal() != null ? compra.getRemitoTotal()
                : recepcion ? totalRecibido.add(cobradoSinMandar) : totalCosto;
        List<RemitoSinProducto> renglones = sinProductoRepository.findByCompraIdOrderById(compra.getId());
        Map<String, Producto> sugeridos = renglones.isEmpty() ? Map.of() : productoService.porCodigos(compra.getProveedor().getId(),
                renglones.stream().flatMap(s -> java.util.Arrays.stream(s.getCodigos().split("\\s+"))).toList());
        List<CompraResponse.SinProducto> sinProducto = renglones.stream()
                .map(s -> {
                    Producto sug = java.util.Arrays.stream(s.getCodigos().split("\\s+")).map(RemitoPdf::sinCeros)
                            .map(sugeridos::get).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                    return new CompraResponse.SinProducto(s.getId(), s.getCodigos(), s.getDescripcion(), s.getUnidadesPorBulto(),
                            s.getBultos(), s.getPrecioUnitario(), sug != null ? sug.getId() : null, sug != null ? sug.getNombre() : null);
                })
                .toList();
        return new CompraResponse(compra.getId(), compra.getProveedor().getId(), compra.getProveedor().getNombre(),
                compra.getLista().getId(), compra.getEstado(), compra.getFecha(),
                compra.getUsuario() != null ? compra.getUsuario().getNombre() : null, compra.getFechaConfirmada(),
                listaService.archivo(compra.getLista().getId()).isPresent(), totalBultos, totalCosto, sobrante, faltante, items,
                compra.getFechaRecibida(), compra.getRemitoNumero(), compra.getRemitoTotal(),
                remitoRepository.existsById(compra.getId()), recepcion, totalRecibido.setScale(2, RoundingMode.HALF_UP),
                pendientes, sinProducto, pedidoService.faltantesDeCompra(compra.getId()), vendeSuelto, esDeposito(compra),
                notaCreditoService.deCompra(compra.getId()), disponibles, aplicadas,
                base.subtract(NotaCreditoProveedorService.total(aplicadas)).setScale(2, RoundingMode.HALF_UP));
    }

    /** Lo pedido por los clientes (sin cancelados), aunque la lista ya no sea la vigente. */
    private Map<Long, List<LineaDeItem>> lineas(Compra compra) {
        return pedidoService.lineasDeItems(compra.getItems().stream().map(i -> i.getItemLista().getId()).toList())
                .stream().collect(Collectors.groupingBy(LineaDeItem::itemListaId));
    }

    private static long pedidas(Map<Long, List<LineaDeItem>> lineas, Long itemListaId) {
        return lineas.getOrDefault(itemListaId, List.of()).stream().mapToLong(LineaDeItem::cantidadTotal).sum();
    }

    /**
     * Cuentas de la recepción de un producto. falta: lo pedido por los clientes que no llegó.
     * extra: lo que llegó por encima de lo comprado. devueltas: lo extra que se devuelve (nunca lo
     * que necesitan los clientes). aStock: lo que queda en el depósito. pagadas: lo que se le paga.
     */
    private record Recepcion(long falta, long extra, long devueltas, long aStock, long pagadas) {
    }

    private static Recepcion recepcion(ItemCompra ic, long pedidas) {
        if (ic.getUnidadesRecibidas() == null) return new Recepcion(0, 0, 0, 0, 0);
        long recibidas = ic.getUnidadesRecibidas();
        long compradas = ic.unidadesCompradas();
        long falta = Math.max(0, pedidas - recibidas);
        long sobrante = Math.max(0, recibidas - pedidas);
        long extra = Math.max(0, recibidas - compradas);
        long devueltas = ic.getDestinoExtra() == DestinoExtra.DEVUELTO ? Math.min(extra, sobrante) : 0;
        return new Recepcion(falta, extra, devueltas, sobrante - devueltas, recibidas - devueltas);
    }

    // ---------------------------------------------------------------- Recepción de la mercadería

    /**
     * Carga el remito en PDF del mayorista: lo que trae cada renglón se busca por código de barras
     * en la lista de la compra. Lo que no viene en el remito queda como "no llegó" (0). Se puede
     * volver a cargar (reemplaza lo anterior) mientras no se cierre la recepción.
     */
    @Transactional
    public CompraResponse cargarRemito(Long compraId, String nombreArchivo, byte[] pdf, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        notaCreditoService.exigirNoAplicada(compraId);
        RemitoPdf.Remito remito = remitoPdf.leer(pdf);

        Map<String, ItemLista> porCodigo = new HashMap<>();
        for (ItemLista item : listaService.itemsDe(compra.getLista().getId())) {
            porCodigo.putIfAbsent(RemitoPdf.sinCeros(item.getProducto().getCodigoBarras()), item);
        }
        // Los recibidos fuera de la lista (de un remito anterior) se vuelven a reconocer por su código.
        for (ItemCompra ic : compra.getItems()) {
            if (!ic.getItemLista().getLista().getId().equals(compra.getLista().getId())) {
                porCodigo.putIfAbsent(RemitoPdf.sinCeros(ic.getItemLista().getProducto().getCodigoBarras()), ic.getItemLista());
            }
        }
        Map<Long, ItemCompra> enCompra = compra.getItems().stream()
                .collect(Collectors.toMap(i -> i.getItemLista().getId(), Function.identity()));
        // Empieza de cero. Lo agregado por un remito anterior y no comprado se reusa si vuelve a aparecer y si no se
        // quita al final (borrarlo y crearlo de nuevo choca con la restricción de un ítem por producto en la compra).
        compra.getItems().forEach(i -> { i.setUnidadesRecibidas(0); i.setCostoRemito(null); i.setDestinoExtra(null); i.setCobradoSinMandar(0); });
        notaCreditoService.sincronizar(compra);
        sinProductoRepository.borrarDeCompra(compraId);

        int encontrados = 0;
        for (RemitoPdf.Renglon r : remito.renglones()) {
            // Primero un código que esté en la compra; si no, cualquiera de la lista.
            ItemLista item = r.codigos().stream().map(porCodigo::get)
                    .filter(i -> i != null && enCompra.containsKey(i.getId())).findFirst()
                    .orElseGet(() -> r.codigos().stream().map(porCodigo::get).filter(java.util.Objects::nonNull).findFirst().orElse(null));
            if (item == null) {
                sinProductoRepository.save(new RemitoSinProducto(compraId, String.join(" ", r.codigos()), r.descripcion(),
                        r.unidadesPorBulto(), r.bultos(), r.precioUnitario()));
                continue;
            }
            encontrados++;
            ItemCompra ic = enCompra.get(item.getId());
            if (ic == null) {
                ic = new ItemCompra(compra, item, 0);
                ic.setUnidadesRecibidas(0);
                compra.getItems().add(ic);
                enCompra.put(item.getId(), ic);
            }
            ic.setUnidadesRecibidas(ic.getUnidadesRecibidas() + r.bultos() * r.unidadesPorBulto());
            ic.setCostoRemito(r.precioUnitario());
        }
        compra.getItems().removeIf(i -> i.unidadesCompradas() == 0 && i.getUnidadesRecibidas() == 0);
        compra.datosRemito(remito.numero(), remito.importeTotal());
        remitoRepository.findById(compraId).ifPresent(remitoRepository::delete);
        remitoRepository.flush();
        remitoRepository.save(new RemitoCompra(compraId, nombreArchivo, pdf));
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Remito " + (remito.numero() != null ? "N° " + remito.numero() + " " : "") + "cargado: "
                        + encontrados + " de " + remito.renglones().size() + " renglones encontrados en la lista");
        return detalle(compra);
    }

    /** Sin remito en PDF: se empieza dando por hecho que llegó todo lo comprado, y se corrige a mano. */
    @Transactional
    public CompraResponse recibirAMano(Long compraId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        for (ItemCompra ic : compra.getItems()) {
            if (ic.getUnidadesRecibidas() == null) {
                ic.setUnidadesRecibidas((int) ic.unidadesCompradas());
            }
        }
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR, "Recepción empezada a mano");
        return detalle(compra);
    }

    /**
     * Vuelve atrás la recepción empezada (remito o a mano) para elegir de nuevo cómo cargarla. Si ya se
     * le sacaron faltantes a pedidos, primero hay que devolverlos.
     */
    @Transactional
    public CompraResponse deshacerRecepcion(Long compraId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        if (!pedidoService.faltantesDeCompra(compraId).isEmpty()) {
            throw new ValidacionNegocioException("Primero devolvé a los pedidos lo que se les sacó por faltantes");
        }
        notaCreditoService.exigirNoAplicada(compraId);
        compra.getItems().forEach(i -> i.setCobradoSinMandar(0));
        notaCreditoService.sincronizar(compra);
        compra.getItems().removeIf(i -> i.unidadesCompradas() == 0);
        compra.getItems().forEach(i -> { i.setUnidadesRecibidas(null); i.setCostoRemito(null); i.setDestinoExtra(null); });
        sinProductoRepository.borrarDeCompra(compraId);
        remitoRepository.findById(compraId).ifPresent(remitoRepository::delete);
        compra.datosRemito(null, null);
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR, "Recepción deshecha");
        return detalle(compra);
    }

    /** Correcciones: lo que llegó de cada producto, su precio y qué hacer con lo que vino de más. */
    @Transactional
    public CompraResponse actualizarRecepcion(Long compraId, RecepcionRequest request, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        Map<Long, ItemCompra> enCompra = compra.getItems().stream()
                .collect(Collectors.toMap(i -> i.getItemLista().getId(), Function.identity()));
        Map<Long, ItemLista> deLaLista = null;
        boolean tocaNota = request.items().stream().map(r -> enCompra.get(r.itemListaId()))
                .anyMatch(ic -> ic != null && ic.getCobradoSinMandar() > 0);
        if (tocaNota) notaCreditoService.exigirNoAplicada(compraId);
        for (RecepcionRequest.Item r : request.items()) {
            ItemCompra ic = enCompra.get(r.itemListaId());
            if (ic == null) {
                if (deLaLista == null) {
                    deLaLista = listaService.itemsDe(compra.getLista().getId()).stream()
                            .collect(Collectors.toMap(ItemLista::getId, Function.identity()));
                }
                ItemLista item = deLaLista.get(r.itemListaId());
                if (item == null) {
                    throw new ValidacionNegocioException("El producto " + r.itemListaId() + " no es de la lista de esta compra");
                }
                ic = new ItemCompra(compra, item, 0);
                compra.getItems().add(ic);
                enCompra.put(item.getId(), ic);
            }
            fijarLlego(ic, r.unidadesRecibidas());
            if (r.costoUnitario() != null) ic.setCostoRemito(r.costoUnitario());
            ic.setDestinoExtra(r.destinoExtra());
        }
        if (tocaNota) notaCreditoService.sincronizar(compra);
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Recepción corregida: " + request.items().size() + " productos");
        return detalle(compra);
    }

    /**
     * Llegó algo que no está en la recepción (el remito no lo trae o no se leyó): se carga a mano. Tiene que ser un
     * producto de la lista de esta compra (en la compra para el depósito, cualquiera del proveedor). Si ya está en la
     * recepción, se le suma lo que llegó.
     */
    @Transactional
    public CompraResponse agregarRecibido(Long compraId, com.distribuidora.compras.dto.RecibidoAManoRequest request, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        if (compra.getItems().stream().allMatch(i -> i.getUnidadesRecibidas() == null)) {
            throw new ValidacionNegocioException("Primero cargá el remito o empezá la recepción a mano");
        }
        Producto producto = productoService.obtener(request.productoId());
        if (!producto.getProveedor().getId().equals(compra.getProveedor().getId())) {
            throw new ValidacionNegocioException(producto.getNombre() + " no es de " + compra.getProveedor().getNombre());
        }
        ItemLista item = itemParaRecibir(compra, producto, request.costoUnitario() != null
                ? request.costoUnitario().setScale(4, RoundingMode.HALF_UP) : producto.getCostoUnitario(), emailUsuario);
        int unidades = request.bultos() * item.getUnidadesPorBulto() + request.unidades();
        if (unidades <= 0) throw new ValidacionNegocioException("Poné cuántos bultos o unidades llegaron");
        ItemLista elegido = item;
        ItemCompra ic = compra.getItems().stream().filter(i -> i.getItemLista().getId().equals(elegido.getId())).findFirst()
                .orElseGet(() -> {
                    ItemCompra nuevo = new ItemCompra(compra, elegido, 0);
                    nuevo.setUnidadesRecibidas(0);
                    compra.getItems().add(nuevo);
                    return nuevo;
                });
        boolean tocaNota = ic.getCobradoSinMandar() > 0;
        if (tocaNota) notaCreditoService.exigirNoAplicada(compraId);
        fijarLlego(ic, (ic.getUnidadesRecibidas() == null ? 0 : ic.getUnidadesRecibidas()) + unidades);
        if (tocaNota) notaCreditoService.sincronizar(compra);
        if (request.costoUnitario() != null) ic.setCostoRemito(request.costoUnitario().setScale(2, RoundingMode.HALF_UP));
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Llegó (cargado a mano): " + unidades + " u. de " + producto.getNombre()
                        + (request.costoUnitario() != null ? " a $" + request.costoUnitario().setScale(2, RoundingMode.HALF_UP) + " c/u" : ""));
        return detalle(compra);
    }

    /**
     * Un renglón del remito que no está en la lista (no lo pedimos: un reemplazo, algo nuevo, otro código): se recibe
     * como cualquier producto. Se elige el producto del proveedor o se crea con los datos del remito; entra a la
     * recepción con lo que dice el remito ("vino de más": al depósito o se devuelve) y se puede marcar cobrado y no vino.
     */
    @Transactional
    public CompraResponse recibirSinProducto(Long compraId, Long sinProductoId, Long productoId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        RemitoSinProducto renglon = sinProductoRepository.findById(sinProductoId)
                .filter(s -> s.getCompraId().equals(compraId))
                .orElseThrow(() -> new RecursoNoEncontradoException("Ese renglón no es del remito de esta compra"));
        Producto producto;
        if (productoId != null) {
            producto = productoService.obtener(productoId);
            if (!producto.getProveedor().getId().equals(compra.getProveedor().getId())) {
                throw new ValidacionNegocioException(producto.getNombre() + " no es de " + compra.getProveedor().getNombre());
            }
        } else {
            List<String> codigos = List.of(renglon.getCodigos().split("\\s+"));
            Producto existente = productoService.porCodigos(compra.getProveedor().getId(), codigos).values().stream().findFirst().orElse(null);
            if (existente != null) {
                producto = existente;
            } else {
                String codigo = codigos.get(0).length() > 30 ? null : codigos.get(0);
                String nombre = renglon.getDescripcion().isBlank() ? "PRODUCTO DEL REMITO " + codigo : renglon.getDescripcion();
                Long id = productoService.crear(new com.distribuidora.catalogo.dto.CrearProductoRequest(compra.getProveedor().getId(),
                        codigo, nombre.length() > 200 ? nombre.substring(0, 200) : nombre, null, Math.max(1, renglon.getUnidadesPorBulto()),
                        renglon.getPrecioUnitario().max(new BigDecimal("0.01")), null, null), emailUsuario).id();
                producto = productoService.obtener(id);
            }
        }
        ItemLista item = itemParaRecibir(compra, producto, renglon.getPrecioUnitario().setScale(4, RoundingMode.HALF_UP), emailUsuario);
        ItemCompra ic = compra.getItems().stream().filter(i -> i.getItemLista().getId().equals(item.getId())).findFirst()
                .orElseGet(() -> {
                    ItemCompra nuevo = new ItemCompra(compra, item, 0);
                    nuevo.setUnidadesRecibidas(0);
                    compra.getItems().add(nuevo);
                    return nuevo;
                });
        boolean tocaNota = ic.getCobradoSinMandar() > 0;
        if (tocaNota) notaCreditoService.exigirNoAplicada(compraId);
        int unidades = renglon.getBultos() * renglon.getUnidadesPorBulto();
        fijarLlego(ic, (ic.getUnidadesRecibidas() == null ? 0 : ic.getUnidadesRecibidas()) + unidades);
        ic.setCostoRemito(renglon.getPrecioUnitario());
        if (tocaNota) notaCreditoService.sincronizar(compra);
        sinProductoRepository.delete(renglon);
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Recibido del remito (no estaba en la lista): " + unidades + " u. de " + producto.getNombre()
                        + " a $" + renglon.getPrecioUnitario().setScale(2, RoundingMode.HALF_UP) + " c/u");
        return detalle(compra);
    }

    /**
     * El ítem con el que se recibe un producto: el de la lista de la compra; si no está, se agrega a una lista aparte
     * de esa compra (oculta: no se ofrece a los clientes). En la compra para el depósito, a su propia lista.
     */
    private ItemLista itemParaRecibir(Compra compra, Producto producto, BigDecimal costo, String emailUsuario) {
        ItemLista enLista = listaService.itemsDe(compra.getLista().getId()).stream()
                .filter(i -> i.getProducto().getId().equals(producto.getId())).findFirst().orElse(null);
        if (enLista != null) return enLista;
        if (esDeposito(compra)) return listaService.itemDeposito(compra.getLista(), producto, costo);
        com.distribuidora.listas.ListaProveedor aparte = compra.getItems().stream().map(i -> i.getItemLista().getLista())
                .filter(l -> !l.getId().equals(compra.getLista().getId())).findFirst()
                .orElseGet(() -> listaService.nuevaParaDeposito(compra.getProveedor(),
                        usuarioRepository.findByEmail(emailUsuario).orElse(null)));
        return listaService.itemDeposito(aparte, producto, costo);
    }

    /**
     * El proveedor cobró en el remito un producto que no mandó: el dueño marca cuántas unidades (0 = ninguna). Con eso se
     * arma la nota de crédito de la compra, que después se aplica en una compra siguiente. Se puede marcar también
     * después de cerrar la recepción, mientras la nota no se haya aplicado.
     */
    @Transactional
    public CompraResponse marcarCobradoSinMandar(Long compraId, Long itemListaId, int unidades, String emailUsuario) {
        Compra compra = obtener(compraId);
        if (compra.getEstado() == EstadoCompra.BORRADOR) throw new ValidacionNegocioException("La compra todavía no se confirmó");
        if (unidades < 0) throw new ValidacionNegocioException("Las unidades no pueden ser negativas");
        ItemCompra ic = compra.getItems().stream().filter(i -> i.getItemLista().getId().equals(itemListaId)).findFirst()
                .orElseThrow(() -> new ValidacionNegocioException("Ese producto no es de esta compra"));
        if (ic.getUnidadesRecibidas() == null) throw new ValidacionNegocioException("Primero cargá el remito o lo que llegó");
        int antes = ic.getCobradoSinMandar();
        if (unidades == antes) return detalle(compra);
        // Lo cobrado y no mandado no llegó: sale de "Llegó" (y vuelve si se desmarca).
        int recibidasAntes = ic.getUnidadesRecibidas();
        int recibidas = recibidasAntes - (unidades - antes);
        if (recibidas < 0) {
            throw new ValidacionNegocioException("Según lo cargado llegaron " + recibidasAntes + " u." + (antes > 0 ? " (más "
                    + antes + " ya marcadas)" : "") + ": no se pueden marcar " + unidades + " como cobradas y no mandadas");
        }
        notaCreditoService.exigirNoAplicada(compraId);
        if (compra.getEstado() == EstadoCompra.RECIBIDA) {
            // Ya cerrada: lo que había entrado al depósito se corrige; lo de los clientes no se toca.
            ItemLista item = ic.getItemLista();
            long pedidas = pedidas(lineas(compra), item.getId());
            Recepcion previa = recepcion(ic, pedidas);
            ic.setUnidadesRecibidas(recibidas);
            Recepcion nueva = recepcion(ic, pedidas);
            if (nueva.falta() > 0) {
                throw new ValidacionNegocioException("Los clientes pidieron " + pedidas + " u. de " + item.getProducto().getNombre()
                        + " y ya se les dio lo que llegó: no se pueden marcar " + unidades + " como no mandadas");
            }
            stockService.corregirCompra(item.getProducto(), (int) (nueva.aStock() - previa.aStock()), ic.costoReal(),
                    item.getUnidadesPorBulto(), item.getPresentacion(), compraId,
                    "Cobrado y no vino (compra N° " + compraId + "): " + antes + " → " + unidades + " u.", emailUsuario);
        } else {
            ic.setUnidadesRecibidas(recibidas);
        }
        ic.setCobradoSinMandar(unidades);
        notaCreditoService.sincronizar(compra);
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Cobrado y no vino: " + ic.getItemLista().getProducto().getNombre() + " " + antes + " → " + unidades + " u.");
        return detalle(compra);
    }

    /**
     * Cambia lo que llegó de un producto. Lo cobrado y no mandado sale de lo que figuraba en el remito: si después llega
     * más, deja de ser "no mandado" (llegó + cobrado y no vino no pasa de lo que figuraba).
     */
    private static void fijarLlego(ItemCompra ic, int llego) {
        if (ic.getCobradoSinMandar() > 0 && ic.getUnidadesRecibidas() != null) {
            int figura = ic.getUnidadesRecibidas() + ic.getCobradoSinMandar();
            ic.setCobradoSinMandar(Math.max(0, figura - llego));
        }
        ic.setUnidadesRecibidas(llego);
    }

    /** Lo que no vino: el dueño elige a qué pedido sacárselo. */
    @Transactional
    public CompraResponse sacarFaltante(Long compraId, FaltanteRequest request, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        if (compra.getItems().stream().noneMatch(i -> i.getItemLista().getId().equals(request.itemListaId()))) {
            throw new ValidacionNegocioException("Ese producto no es de esta compra");
        }
        pedidoService.sacarPorFaltante(request.pedidoId(), request.itemListaId(), request.unidades(), compraId, emailUsuario);
        return detalle(compra);
    }

    @Transactional
    public CompraResponse devolverFaltante(Long compraId, Long faltanteId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        if (pedidoService.faltantesDeCompra(compraId).stream().noneMatch(f -> f.id().equals(faltanteId))) {
            throw new RecursoNoEncontradoException("Ese faltante no es de esta compra");
        }
        pedidoService.devolverFaltante(faltanteId, emailUsuario);
        return detalle(compra);
    }

    /**
     * Cierra la recepción: todo lo pedido por los clientes tiene que haber llegado (o habérsele
     * sacado a algún pedido) y lo que vino de más tiene que estar decidido. Lo que sobra entra al
     * depósito con el costo del remito, y ese costo pasa a las líneas de los pedidos (ganancia real).
     */
    @Transactional
    public CompraResponse cerrarRecepcion(Long compraId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirConfirmada(compra);
        if (compra.getItems().stream().allMatch(i -> i.getUnidadesRecibidas() == null)) {
            throw new ValidacionNegocioException("Primero cargá el remito o lo que llegó");
        }
        Map<Long, List<LineaDeItem>> lineas = lineas(compra);
        List<String> problemas = new ArrayList<>();
        for (ItemCompra ic : compra.getItems()) {
            if (ic.getUnidadesRecibidas() == null) ic.setUnidadesRecibidas(0);
            Recepcion r = recepcion(ic, pedidas(lineas, ic.getItemLista().getId()));
            String nombre = ic.getItemLista().getProducto().getNombre();
            if (r.falta() > 0) problemas.add(nombre + ": faltan " + r.falta() + " u. para los clientes");
            else if (r.extra() > 0 && ic.getDestinoExtra() == null) problemas.add(nombre + ": decidí qué hacer con lo que vino de más");
        }
        if (!problemas.isEmpty()) {
            throw new ValidacionNegocioException("Falta resolver " + problemas.size() + " productos. "
                    + String.join("; ", problemas.subList(0, Math.min(3, problemas.size()))));
        }
        long aStock = 0;
        for (ItemCompra ic : compra.getItems()) {
            ItemLista item = ic.getItemLista();
            Recepcion r = recepcion(ic, pedidas(lineas, item.getId()));
            if (r.aStock() > 0) {
                stockService.ingresarDeCompra(item.getProducto(), (int) r.aStock(), ic.costoReal(), item.getUnidadesPorBulto(),
                        item.getPresentacion(), compraId, emailUsuario);
                aStock += r.aStock();
                if (esDeposito(compra)) {
                    // El producto cargado a mano queda con el último costo al que se compró.
                    item.getProducto().setCostoUnitario(ic.costoReal());
                }
            }
            if (ic.getCostoRemito() != null && ic.getCostoRemito().compareTo(item.getCostoUnitario()) != 0) {
                pedidoService.actualizarCostoDeItem(item.getId(), ic.getCostoRemito());
            }
        }
        compra.recibir();
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Mercadería de " + compra.getProveedor().getNombre() + " recibida" + (aStock > 0 ? " (" + aStock + " u. al depósito)" : ""));
        return detalle(compra);
    }

    /**
     * Reabre la recepción cerrada para corregir un error: saca del depósito lo que entró con la compra (si sigue ahí)
     * y la vuelve a confirmada con todo lo cargado; al cerrarla de nuevo se recalculan stock y costos.
     */
    @Transactional
    public CompraResponse reabrirRecepcion(Long compraId, String emailUsuario) {
        Compra compra = obtener(compraId);
        if (compra.getEstado() != EstadoCompra.RECIBIDA) {
            throw new ConflictoException("La recepción de esta compra no está cerrada");
        }
        // Con pedidos ya entregados, cambiar lo que llegó dejaría a esos clientes con mercadería que "no vino".
        List<String> entregados = lineas(compra).values().stream().flatMap(List::stream)
                .filter(l -> l.estado() == com.distribuidora.pedidos.EstadoPedido.ENTREGADO)
                .map(l -> "N° " + l.pedidoId() + " (" + l.clienteNombre() + ")").distinct().sorted().toList();
        if (!entregados.isEmpty()) {
            throw new ValidacionNegocioException("No se puede reabrir: ya se entregaron pedidos con productos de esta compra: "
                    + String.join(", ", entregados.subList(0, Math.min(5, entregados.size())))
                    + (entregados.size() > 5 ? " y " + (entregados.size() - 5) + " más" : ""));
        }
        stockService.revertirCompra(compraId, compra.getFechaRecibida(),
                compra.getItems().stream().map(i -> i.getItemLista().getProducto().getId()).toList(), emailUsuario);
        compra.reabrirRecepcion();
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Recepción de " + compra.getProveedor().getNombre() + " reabierta para corregir");
        return detalle(compra);
    }

    @Transactional(readOnly = true)
    public ArchivoCompra remito(Long compraId) {
        RemitoCompra r = remitoRepository.findById(compraId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Esta compra no tiene remito cargado"));
        return new ArchivoCompra(r.getNombre() != null ? r.getNombre() : "remito.pdf", r.getDatos());
    }

    private static void exigirConfirmada(Compra compra) {
        if (compra.getEstado() == EstadoCompra.BORRADOR) {
            throw new ConflictoException("Primero confirmá la compra");
        }
        if (compra.getEstado() == EstadoCompra.RECIBIDA) {
            throw new ConflictoException("La mercadería de esta compra ya se recibió");
        }
    }

    private Map<Long, BultoConsolidado> consolidado() {
        return pedidoService.bultosDeLaSemana().stream()
                .collect(Collectors.toMap(BultoConsolidado::itemListaId, Function.identity()));
    }

    /** Lo sugerido: al bulto entero hacia arriba o, si el proveedor vende por unidad, exactamente lo pedido. */
    private static ItemCompra sugerido(Compra compra, ItemLista item, long pedidas) {
        int porBulto = item.getUnidadesPorBulto();
        if (!compra.getProveedor().isVendeSuelto()) {
            return new ItemCompra(compra, item, (int) sugeridos(pedidas, porBulto));
        }
        ItemCompra ic = new ItemCompra(compra, item, (int) (pedidas / porBulto));
        ic.setUnidadesSueltas((int) (pedidas % porBulto));
        return ic;
    }

    private static long sugeridos(long unidades, int porBulto) {
        return (unidades + porBulto - 1) / porBulto;
    }

    private Compra obtener(Long id) {
        return compraRepository.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Compra no encontrada: " + id));
    }

    private static void exigirBorrador(Compra compra) {
        if (compra.getEstado() != EstadoCompra.BORRADOR) {
            throw new ConflictoException("La compra ya está confirmada");
        }
    }
}
