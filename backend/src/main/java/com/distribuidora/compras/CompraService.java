package com.distribuidora.compras;

import com.distribuidora.compras.dto.BultosRequest;
import com.distribuidora.compras.dto.CompraResponse;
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

    public CompraService(CompraRepository compraRepository, ListaService listaService, PedidoService pedidoService,
                         ExcelCompra excelCompra, UsuarioRepository usuarioRepository, AuditoriaService auditoriaService,
                         StockService stockService) {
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
                        c.getItems().stream().mapToLong(ItemCompra::getBultos).sum(), null, 0, 0, List.of()))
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
                compra.getItems().add(new ItemCompra(compra, item, (int) sugeridos(b.unidadesPedidas(), item.getUnidadesPorBulto())));
            }
        }
        compra = compraRepository.save(compra);
        auditoriaService.registrar(emailUsuario, "Compra", compra.getId(), AccionAuditoria.CREAR,
                "Cierre de pedidos de " + lista.getProveedor().getNombre() + ": " + compra.getItems().size() + " productos");
        return detalle(compra);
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
            if (item != null) {
                item.setBultos(r.bultos());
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
            compra.getItems().add(new ItemCompra(compra, itemLista, r.bultos()));
        }
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                request.items().size() + " productos ajustados");
        return detalle(compra);
    }

    @Transactional
    public CompraResponse confirmar(Long compraId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirBorrador(compra);
        compra.confirmar();
        // Lo que se compra de más (bultos enteros menos lo pedido) queda en el depósito.
        Map<Long, BultoConsolidado> pedidos = consolidado();
        long aStock = 0;
        for (ItemCompra ic : compra.getItems()) {
            ItemLista item = ic.getItemLista();
            BultoConsolidado b = pedidos.get(item.getId());
            long sobrante = (long) ic.getBultos() * item.getUnidadesPorBulto() - (b != null ? b.unidadesPedidas() : 0);
            if (sobrante > 0) {
                stockService.ingresarDeCompra(item.getProducto(), (int) sobrante, item.getCostoUnitario(),
                        item.getUnidadesPorBulto(), item.getPresentacion(), compraId, emailUsuario);
                aStock += sobrante;
            }
        }
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Compra a " + compra.getProveedor().getNombre() + " confirmada" + (aStock > 0 ? " (" + aStock + " u. al depósito)" : ""));
        return detalle(compra);
    }

    /** Vuelve a abrir la toma de pedidos (descarta la compra en borrador). */
    @Transactional
    public void reabrir(Long compraId, String emailUsuario) {
        Compra compra = obtener(compraId);
        exigirBorrador(compra);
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
        String fecha = LocalDate.now(ZoneId.systemDefault()).toString();
        return new ArchivoCompra("Pedido " + compra.getProveedor().getNombre() + " " + fecha + ".xlsx", r.contenido());
    }

    private CompraResponse detalle(Compra compra) {
        Map<Long, BultoConsolidado> pedidos = consolidado();
        Map<Long, List<LineaDeItem>> lineas = pedidoService.lineasDeItems(
                        compra.getItems().stream().map(i -> i.getItemLista().getId()).toList())
                .stream().collect(Collectors.groupingBy(LineaDeItem::itemListaId));

        List<ItemCompraResponse> items = new ArrayList<>();
        long totalBultos = 0, sobrante = 0, faltante = 0;
        BigDecimal totalCosto = BigDecimal.ZERO;
        for (ItemCompra ic : compra.getItems()) {
            ItemLista item = ic.getItemLista();
            int porBulto = item.getUnidadesPorBulto();
            BultoConsolidado b = pedidos.get(item.getId());
            long pedidas = b != null ? b.unidadesPedidas() : 0;
            long compradas = (long) ic.getBultos() * porBulto;
            long diferencia = compradas - pedidas;
            BigDecimal costo = item.getCostoUnitario().multiply(BigDecimal.valueOf(compradas)).setScale(2, RoundingMode.HALF_UP);
            totalBultos += ic.getBultos();
            totalCosto = totalCosto.add(costo);
            if (diferencia > 0) sobrante += diferencia;
            if (diferencia < 0) faltante -= diferencia;
            items.add(new ItemCompraResponse(item.getId(), item.getProducto().getCodigoBarras(), item.getProducto().getNombre(),
                    item.getPresentacion(), item.getRubro(), porBulto, pedidas, sugeridos(pedidas, porBulto), ic.getBultos(),
                    compradas, diferencia, item.getCostoUnitario(), costo, lineas.getOrDefault(item.getId(), List.of())));
        }
        items.sort(Comparator.comparing(ItemCompraResponse::nombre));
        return new CompraResponse(compra.getId(), compra.getProveedor().getId(), compra.getProveedor().getNombre(),
                compra.getLista().getId(), compra.getEstado(), compra.getFecha(),
                compra.getUsuario() != null ? compra.getUsuario().getNombre() : null, compra.getFechaConfirmada(),
                listaService.archivo(compra.getLista().getId()).isPresent(), totalBultos, totalCosto, sobrante, faltante, items);
    }

    private Map<Long, BultoConsolidado> consolidado() {
        return pedidoService.bultosDeLaSemana().stream()
                .collect(Collectors.toMap(BultoConsolidado::itemListaId, Function.identity()));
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
