package com.distribuidora.pedidos;

import com.distribuidora.clientes.Cliente;
import com.distribuidora.clientes.ClienteService;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.Rol;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.core.util.RangoFechas;
import com.distribuidora.listas.ListaService;
import com.distribuidora.listas.Oferta;
import com.distribuidora.pedidos.dto.BultoConsolidado;
import com.distribuidora.pedidos.dto.FaltanteResponse;
import com.distribuidora.pedidos.dto.RoturaRequest;
import com.distribuidora.pedidos.dto.RoturaResponse;
import com.distribuidora.pedidos.dto.ItemPedidoRequest;
import com.distribuidora.pedidos.dto.PedidoRequest;
import com.distribuidora.pedidos.dto.PedidoResponse;
import com.distribuidora.stock.StockService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PedidoService {

    private final PedidoRepository pedidoRepository;
    private final ClienteService clienteService;
    private final ListaService listaService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final StockService stockService;
    private final FaltantePedidoRepository faltanteRepository;
    private final com.distribuidora.clientes.MargenClienteService margenClienteService;
    private final RoturaPedidoRepository roturaRepository;

    public PedidoService(PedidoRepository pedidoRepository, ClienteService clienteService, ListaService listaService,
                         UsuarioRepository usuarioRepository, AuditoriaService auditoriaService,
                         StockService stockService, FaltantePedidoRepository faltanteRepository,
                         com.distribuidora.clientes.MargenClienteService margenClienteService,
                         RoturaPedidoRepository roturaRepository) {
        this.margenClienteService = margenClienteService;
        this.roturaRepository = roturaRepository;
        this.faltanteRepository = faltanteRepository;
        this.pedidoRepository = pedidoRepository;
        this.clienteService = clienteService;
        this.listaService = listaService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
        this.stockService = stockService;
    }

    /** El vendedor solo ve sus pedidos; dueño y depósito ven todos. */
    @Transactional(readOnly = true)
    public List<PedidoResponse> buscar(Long clienteId, Long vendedorId, EstadoPedido estado, LocalDate desde,
                                       LocalDate hasta, String emailUsuario) {
        Usuario usuario = usuario(emailUsuario);
        if (usuario.getRol() == Rol.VENDEDOR) {
            vendedorId = usuario.getId();
        }
        Instant inicio = desde != null ? RangoFechas.inicioDelDia(desde) : Instant.EPOCH;
        Instant fin = hasta != null ? RangoFechas.finDelDia(hasta) : Instant.now().plusSeconds(86_400);
        List<Pedido> pedidos = pedidoRepository.buscar(clienteId, vendedorId, estado, inicio, fin);
        Map<Long, Long> cantidades = new HashMap<>();
        Map<Long, BigDecimal> costos = new HashMap<>();
        if (!pedidos.isEmpty()) {
            for (Object[] fila : pedidoRepository.resumirItems(pedidos.stream().map(Pedido::getId).toList())) {
                cantidades.put((Long) fila[0], (Long) fila[1]);
                costos.put((Long) fila[0], ((BigDecimal) fila[2]).setScale(2, RoundingMode.HALF_UP));
            }
        }
        // El vendedor no ve costos (igual que en la lista de la semana).
        boolean verCostos = usuario.getRol() == Rol.DUENO;
        return pedidos.stream().map(p -> PedidoResponse.resumen(p, cantidades.getOrDefault(p.getId(), 0L),
                verCostos ? costos.getOrDefault(p.getId(), BigDecimal.ZERO) : null)).toList();
    }

    @Transactional(readOnly = true)
    public PedidoResponse detalle(Long id, String emailUsuario) {
        Pedido pedido = obtener(id);
        Usuario usuario = usuario(emailUsuario);
        verificarAcceso(pedido, usuario);
        boolean verCostos = usuario.getRol() == Rol.DUENO;
        return PedidoResponse.detalle(pedido, faltanteRepository.findDePedido(id).stream().map(FaltanteResponse::from).toList(),
                roturaRepository.findDePedido(id).stream().map(r -> RoturaResponse.from(r, verCostos)).toList());
    }

    /**
     * Se rompió en el reparto: esas unidades se le sacan al pedido (el cliente no las paga) y quedan como pérdida de
     * mercadería al costo. Lo del depósito no vuelve al stock. Solo con el pedido pendiente.
     */
    @Transactional
    public PedidoResponse registrarRotura(Long pedidoId, RoturaRequest request, String emailUsuario) {
        Usuario usuario = usuario(emailUsuario);
        Pedido pedido = obtener(pedidoId);
        verificarAcceso(pedido, usuario);
        if (pedido.getEstado() != EstadoPedido.PENDIENTE) {
            throw new ConflictoException("El pedido ya está " + pedido.getEstado().name().toLowerCase()
                    + ": para lo que se rompió o devolvió después de entregar, hacé una nota de crédito");
        }
        ItemPedido linea = pedido.getItems().stream().filter(i -> i.clave().equals(request.clave())).findFirst()
                .orElseThrow(() -> new ValidacionNegocioException("El pedido no tiene ese producto"));
        if (request.unidades() > linea.getCantidadTotal()) {
            throw new ValidacionNegocioException("El pedido tiene " + linea.getCantidadTotal() + " u. de " + linea.getDescripcion());
        }
        roturaRepository.save(new RoturaPedido(linea, request.unidades(), request.motivo().trim(), usuario));
        int quedan = linea.getCantidadTotal() - request.unidades();
        if (quedan == 0) pedido.getItems().remove(linea);
        else linea.setCantidadTotal(quedan);
        pedido.recalcularTotal();
        auditoriaService.registrar(emailUsuario, "Pedido", pedidoId, AccionAuditoria.ACTUALIZAR,
                "Se rompió en el reparto: " + request.unidades() + " u. de " + linea.getDescripcion() + " ("
                        + request.motivo().trim() + "; total $" + pedido.getTotal() + ")");
        return detalle(pedidoId, emailUsuario);
    }

    /** Fue un error: las unidades vuelven al pedido con el precio que tenían y deja de contar como pérdida. */
    @Transactional
    public PedidoResponse deshacerRotura(Long roturaId, String emailUsuario) {
        RoturaPedido rotura = roturaRepository.findById(roturaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Rotura no encontrada: " + roturaId));
        Pedido pedido = obtener(rotura.getPedido().getId());
        exigirPendiente(pedido);
        ItemPedido linea = pedido.getItems().stream().filter(i -> i.clave().equals(rotura.clave())).findFirst()
                .orElseGet(() -> {
                    ItemPedido nueva;
                    if (rotura.isDesdeStock()) {
                        nueva = new ItemPedido(pedido, rotura.getProducto(), rotura.getPresentacion(), rotura.getUnidadesPorBulto(),
                                rotura.getPrecioUnitario(), rotura.getCostoUnitario());
                    } else {
                        nueva = new ItemPedido(pedido, rotura.getItemLista(), rotura.getPrecioUnitario());
                        nueva.setCostoUnitario(rotura.getCostoUnitario());
                    }
                    pedido.getItems().add(nueva);
                    return nueva;
                });
        linea.setCantidadTotal(linea.getCantidadTotal() + rotura.getUnidades());
        pedido.recalcularTotal();
        roturaRepository.delete(rotura);
        auditoriaService.registrar(emailUsuario, "Pedido", pedido.getId(), AccionAuditoria.ACTUALIZAR,
                "Se deshizo la rotura de " + rotura.getUnidades() + " u. de " + rotura.getDescripcion() + " (total $" + pedido.getTotal() + ")");
        return detalle(pedido.getId(), emailUsuario);
    }

    @Transactional
    public PedidoResponse crear(PedidoRequest request, String emailUsuario) {
        Usuario usuario = usuario(emailUsuario);
        Pedido pedido = new Pedido(clienteActivo(request.clienteId()), usuario);
        pedido.setObservaciones(vacioANull(request.observaciones()));
        List<String> precios = new java.util.ArrayList<>();
        Map<Long, Integer> stock = aplicarItems(pedido, request.items(), new java.util.ArrayList<>(), usuario, precios);
        pedido = pedidoRepository.save(pedido);
        moverStock(pedido.getId(), stock, emailUsuario);
        auditoriaService.registrar(emailUsuario, "Pedido", pedido.getId(), AccionAuditoria.CREAR,
                "Pedido de " + pedido.getCliente().getNombre() + " por $" + pedido.getTotal() + preciosEspeciales(precios));
        return PedidoResponse.detalle(pedido);
    }

    /**
     * Edita un pedido pendiente. Las líneas que ya estaban conservan el precio con el que se tomaron
     * (aunque su lista ya no esté vigente); las nuevas tienen que ser de la lista de la semana.
     */
    @Transactional
    public PedidoResponse actualizar(Long id, PedidoRequest request, String emailUsuario) {
        Pedido pedido = obtener(id);
        verificarAcceso(pedido, usuario(emailUsuario));
        exigirPendiente(pedido);
        String totalAnterior = pedido.getTotal().toPlainString();
        if (!pedido.getCliente().getId().equals(request.clienteId())) {
            pedido.setCliente(clienteActivo(request.clienteId()));
        }
        pedido.setObservaciones(vacioANull(request.observaciones()));
        List<Liberada> liberadas = new java.util.ArrayList<>();
        List<String> precios = new java.util.ArrayList<>();
        moverStock(id, aplicarItems(pedido, request.items(), liberadas, usuario(emailUsuario), precios), emailUsuario);
        volverAlDeposito(id, liberadas, emailUsuario);
        String recalculo = "";
        if (Boolean.TRUE.equals(request.recalcularPrecios())) {
            if (usuario(emailUsuario).getRol() != com.distribuidora.core.usuario.Rol.DUENO) {
                throw new ValidacionNegocioException("Solo el dueño puede recalcular los precios de un pedido");
            }
            recalculo = " (precios recalculados: " + recalcularPrecios(pedido) + " líneas)";
        }
        auditoriaService.registrar(emailUsuario, "Pedido", id, AccionAuditoria.ACTUALIZAR,
                "Pedido editado: $" + totalAnterior + " → $" + pedido.getTotal() + recalculo + preciosEspeciales(precios));
        return PedidoResponse.detalle(pedido);
    }

    @Transactional
    public PedidoResponse entregar(Long id, String emailUsuario) {
        Pedido pedido = obtener(id);
        verificarAcceso(pedido, usuario(emailUsuario));
        exigirPendiente(pedido);
        pedido.entregar();
        auditoriaService.registrar(emailUsuario, "Pedido", id, AccionAuditoria.ACTUALIZAR, "Pedido entregado");
        return PedidoResponse.detalle(pedido);
    }

    @Transactional
    public PedidoResponse cancelar(Long id, String emailUsuario) {
        Pedido pedido = obtener(id);
        verificarAcceso(pedido, usuario(emailUsuario));
        exigirPendiente(pedido);
        pedido.cancelar();
        Map<Long, Integer> devueltos = new HashMap<>();
        pedido.getItems().stream().filter(ItemPedido::isDesdeStock)
                .forEach(i -> devueltos.merge(i.getProducto().getId(), -i.getCantidadTotal(), Integer::sum));
        moverStock(id, devueltos, emailUsuario);
        volverAlDeposito(id, pedido.getItems().stream().filter(i -> !i.isDesdeStock())
                .map(i -> new Liberada(i, i.getCantidadTotal())).toList(), emailUsuario);
        auditoriaService.registrar(emailUsuario, "Pedido", id, AccionAuditoria.ACTUALIZAR, "Pedido cancelado");
        return PedidoResponse.detalle(pedido);
    }

    /**
     * El dueño cambió un margen (por ejemplo, el especial de un cliente) y quiere que un pedido pendiente ya
     * tomado lo refleje. Esto solo dice qué precio tendría hoy cada línea (mismo costo, márgenes actuales); la
     * pantalla los muestra y se guardan recién al guardar el pedido con recalcularPrecios = true.
     */
    @Transactional(readOnly = true)
    public List<com.distribuidora.pedidos.dto.PrecioActualResponse> preciosActuales(Long id) {
        Pedido pedido = obtener(id);
        exigirPendiente(pedido);
        return preciosDeHoy(pedido).entrySet().stream()
                .map(e -> new com.distribuidora.pedidos.dto.PrecioActualResponse(e.getKey(), e.getValue()))
                .toList();
    }

    /** clave de línea → precio de hoy. Las que no se pueden recalcular (ya no están en el depósito) no figuran. */
    private Map<String, java.math.BigDecimal> preciosDeHoy(Pedido pedido) {
        com.distribuidora.catalogo.MargenesCliente margenesCliente = margenClienteService.margenesDe(pedido.getCliente().getId());
        Map<Long, Oferta> ofertas = listaService.ofertas(pedido.getItems().stream()
                .filter(i -> !i.isDesdeStock()).map(i -> i.getItemLista().getId()).toList(), margenesCliente);
        Map<String, java.math.BigDecimal> precios = new HashMap<>();
        for (ItemPedido linea : pedido.getItems()) {
            if (linea.isDesdeStock()) {
                try {
                    precios.put(linea.clave(), stockService.precioDeVenta(linea.getProducto().getId(), margenesCliente).precioUnitario());
                } catch (ValidacionNegocioException e) {
                    // ya no figura en el depósito: conserva su precio
                }
            } else {
                Oferta oferta = ofertas.get(linea.getItemLista().getId());
                if (oferta != null) precios.put(linea.clave(), oferta.precio().precioUnitario());
            }
        }
        return precios;
    }

    /**
     * Se corrigió el formato (unidades por bulto o precio por caja/unidad) de un producto de la lista: los
     * pedidos pendientes que lo tienen mantienen los bultos pedidos y se les recalculan unidades, costo y
     * precio (con los márgenes del cliente; el precio propio o descuento del dueño se respeta). Devuelve
     * cuántos pedidos cambiaron.
     */
    @Transactional
    public int corregirFormatoDeItem(com.distribuidora.listas.ItemLista item, String emailUsuario) {
        int cambiados = 0;
        for (Pedido pedido : pedidoRepository.pendientesConItem(item.getId())) {
            java.math.BigDecimal totalAnterior = pedido.getTotal();
            for (ItemPedido linea : pedido.getItems()) {
                if (!linea.isDesdeStock() && linea.getItemLista().getId().equals(item.getId())) {
                    linea.corregirFormato(item.getUnidadesPorBulto(), item.getCostoUnitario());
                }
            }
            Map<String, java.math.BigDecimal> precios = preciosDeHoy(pedido);
            for (ItemPedido linea : pedido.getItems()) {
                if (!linea.isDesdeStock() && linea.getItemLista().getId().equals(item.getId()) && precios.containsKey(linea.clave())) {
                    linea.setPrecioLista(precios.get(linea.clave()));
                }
            }
            pedido.recalcularTotal();
            cambiados++;
            auditoriaService.registrar(emailUsuario, "Pedido", pedido.getId(), AccionAuditoria.ACTUALIZAR,
                    "Corregido " + item.getProducto().getNombre() + " (bulto x " + item.getUnidadesPorBulto()
                            + ", precio " + (Boolean.TRUE.equals(item.getPrecioPorBulto()) ? "por caja" : "por unidad")
                            + "): $" + totalAnterior + " → $" + pedido.getTotal());
        }
        return cambiados;
    }

    /** Aplica los precios de hoy a todas las líneas; devuelve cuántas cambiaron. */
    private int recalcularPrecios(Pedido pedido) {
        Map<String, java.math.BigDecimal> precios = preciosDeHoy(pedido);
        int cambiadas = 0;
        for (ItemPedido linea : pedido.getItems()) {
            java.math.BigDecimal nuevo = precios.get(linea.clave());
            if (nuevo != null && nuevo.compareTo(linea.getPrecioLista()) != 0) {
                linea.setPrecioLista(nuevo);
                cambiadas++;
            }
        }
        pedido.recalcularTotal();
        return cambiadas;
    }

    /**
     * Consolidado de la semana: por cada producto de las listas vigentes, cuántas unidades se pidieron
     * entre todos los pedidos (no cancelados) y cómo queda en bultos. Lo ven todos los vendedores,
     * para poder completar los bultos abiertos.
     */
    @Transactional(readOnly = true)
    public List<BultoConsolidado> bultosDeLaSemana(String emailUsuario) {
        Usuario usuario = usuario(emailUsuario);
        // Quién pidió cada producto: al vendedor solo le mostramos sus pedidos.
        return bultosDeLaSemana(usuario.getRol() == Rol.VENDEDOR ? usuario.getId() : null);
    }

    /** Para uso interno (compras): con todos los pedidos. */
    public List<BultoConsolidado> bultosDeLaSemana() {
        return bultosDeLaSemana((Long) null);
    }

    private List<BultoConsolidado> bultosDeLaSemana(Long soloVendedorId) {
        Map<Long, List<BultoConsolidado.QuienPidio>> quienes = new HashMap<>();
        for (Object[] f : pedidoRepository.lineasDeLaSemana()) {
            if (soloVendedorId != null && !soloVendedorId.equals(f[3])) continue;
            quienes.computeIfAbsent((Long) f[0], k -> new java.util.ArrayList<>()).add(new BultoConsolidado.QuienPidio(
                    (Long) f[1], (String) f[2], (Integer) f[4], (Integer) f[5], (Integer) f[6]));
        }
        Map<Long, long[]> pedidas = new HashMap<>();
        for (Object[] fila : pedidoRepository.unidadesPedidasDeLaSemana()) {
            pedidas.put((Long) fila[0], new long[]{((Number) fila[1]).longValue(), ((Number) fila[2]).longValue()});
        }
        Map<Long, Oferta> ofertas = listaService.ofertas(pedidas.keySet());
        return pedidas.entrySet().stream()
                .filter(e -> ofertas.containsKey(e.getKey()))
                .map(e -> {
                    var item = ofertas.get(e.getKey()).item();
                    int porBulto = item.getUnidadesPorBulto();
                    long unidades = e.getValue()[0];
                    long sueltas = unidades % porBulto;
                    return new BultoConsolidado(item.getId(), item.getProducto().getId(), item.getProducto().getNombre(),
                            item.getPresentacion(), item.getLista().getProveedor().getNombre(), porBulto, unidades,
                            unidades / porBulto, sueltas, sueltas == 0 ? 0 : porBulto - sueltas, e.getValue()[1],
                            item.getLista().isPedidosCerrados(), quienes.getOrDefault(item.getId(), List.of()));
                })
                .sorted(java.util.Comparator.comparing(BultoConsolidado::nombre))
                .toList();
    }

    /**
     * El mayorista no entregó todo: se le sacan unidades a la línea de un pedido pendiente y queda
     * anotado como faltante ("no vino"). Si la línea queda en 0 se quita del pedido.
     */
    @Transactional
    public FaltanteResponse sacarPorFaltante(Long pedidoId, Long itemListaId, int unidades, Long compraId, String emailUsuario) {
        if (unidades <= 0) {
            throw new ValidacionNegocioException("Indicá cuántas unidades se le sacan");
        }
        Pedido pedido = obtener(pedidoId);
        if (pedido.getEstado() != EstadoPedido.PENDIENTE) {
            throw new ConflictoException("El pedido N° " + pedidoId + " ya está " + pedido.getEstado().name().toLowerCase()
                    + ": no se le puede sacar mercadería");
        }
        ItemPedido linea = pedido.getItems().stream()
                .filter(i -> !i.isDesdeStock() && i.getItemLista().getId().equals(itemListaId))
                .findFirst()
                .orElseThrow(() -> new ValidacionNegocioException("El pedido N° " + pedidoId + " no tiene ese producto"));
        if (unidades > linea.getCantidadTotal()) {
            throw new ValidacionNegocioException("El pedido N° " + pedidoId + " tiene " + linea.getCantidadTotal()
                    + " u. de " + linea.getDescripcion());
        }
        Usuario usuario = usuario(emailUsuario);
        FaltantePedido faltante = faltanteRepository.findDe(pedidoId, itemListaId, compraId)
                .map(f -> { f.sumar(unidades); return f; })
                .orElseGet(() -> new FaltantePedido(linea, unidades, compraId, usuario));
        faltante = faltanteRepository.save(faltante);
        int quedan = linea.getCantidadTotal() - unidades;
        if (quedan == 0) pedido.getItems().remove(linea);
        else linea.setCantidadTotal(quedan);
        pedido.recalcularTotal();
        auditoriaService.registrar(emailUsuario, "Pedido", pedidoId, AccionAuditoria.ACTUALIZAR,
                "No vino del mayorista: se sacaron " + unidades + " u. de " + linea.getDescripcion() + " (total $" + pedido.getTotal() + ")");
        return FaltanteResponse.from(faltante);
    }

    /** Fue un error: las unidades vuelven al pedido con el precio que se había tomado. */
    @Transactional
    public void devolverFaltante(Long faltanteId, String emailUsuario) {
        FaltantePedido faltante = faltanteRepository.findById(faltanteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Faltante no encontrado: " + faltanteId));
        Pedido pedido = obtener(faltante.getPedido().getId());
        exigirPendiente(pedido);
        ItemPedido linea = pedido.getItems().stream()
                .filter(i -> !i.isDesdeStock() && i.getItemLista().getId().equals(faltante.getItemLista().getId()))
                .findFirst()
                .orElseGet(() -> {
                    ItemPedido nueva = new ItemPedido(pedido, faltante.getItemLista(), faltante.getPrecioUnitario());
                    nueva.setCostoUnitario(faltante.getCostoUnitario());
                    pedido.getItems().add(nueva);
                    return nueva;
                });
        linea.setCantidadTotal(linea.getCantidadTotal() + faltante.getUnidades());
        pedido.recalcularTotal();
        faltanteRepository.delete(faltante);
        auditoriaService.registrar(emailUsuario, "Pedido", pedido.getId(), AccionAuditoria.ACTUALIZAR,
                "Se devolvieron " + faltante.getUnidades() + " u. de " + faltante.getDescripcion() + " (total $" + pedido.getTotal() + ")");
    }

    @Transactional(readOnly = true)
    public List<FaltanteResponse> faltantesDeCompra(Long compraId) {
        return faltanteRepository.findDeCompra(compraId).stream().map(FaltanteResponse::from).toList();
    }

    /**
     * Al recibir la mercadería, el costo real es el del remito del mayorista: se actualiza en las
     * líneas de los pedidos (para la ganancia). Al cliente se le respeta el precio que se le tomó.
     */
    @Transactional
    public void actualizarCostoDeItem(Long itemListaId, BigDecimal costoUnitario) {
        pedidoRepository.actualizarCostoDeItem(itemListaId, costoUnitario);
    }

    /** Para compras: en qué pedidos está cada ítem (para ver a quién afecta comprar de menos). */
    @Transactional(readOnly = true)
    public List<com.distribuidora.pedidos.dto.LineaDeItem> lineasDeItems(java.util.Collection<Long> itemListaIds) {
        return itemListaIds.isEmpty() ? List.of() : pedidoRepository.lineasDeItems(itemListaIds);
    }

    /** Para cuenta corriente: total entregado (lo que se le vendió) por cliente. */
    @Transactional(readOnly = true)
    public Map<Long, java.math.BigDecimal> totalEntregadoPorCliente() {
        Map<Long, java.math.BigDecimal> totales = new HashMap<>();
        for (Object[] fila : pedidoRepository.totalEntregadoPorCliente()) {
            totales.put((Long) fila[0], (java.math.BigDecimal) fila[1]);
        }
        return totales;
    }

    /** Para cuenta corriente: los pedidos entregados de un cliente (son los que generan deuda). */
    @Transactional(readOnly = true)
    public List<Pedido> entregadosDeCliente(Long clienteId) {
        return pedidoRepository.entregadosDeCliente(clienteId);
    }

    /** Para cobros: el pedido, verificando que sea de ese cliente y no esté cancelado. */
    @Transactional(readOnly = true)
    public Pedido paraCobrar(Long pedidoId, Long clienteId) {
        Pedido pedido = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + pedidoId));
        if (!pedido.getCliente().getId().equals(clienteId)) {
            throw new ValidacionNegocioException("El pedido " + pedidoId + " es de otro cliente");
        }
        if (pedido.getEstado() == EstadoPedido.CANCELADO) {
            throw new ValidacionNegocioException("El pedido " + pedidoId + " está cancelado");
        }
        return pedido;
    }

    /**
     * Aplica las líneas pedidas. Devuelve, por producto del depósito, cuántas unidades más se lleva
     * este pedido (negativo = devuelve); se mueven después con {@link #moverStock}, cuando el pedido ya tiene id.
     */
    private Map<Long, Integer> aplicarItems(Pedido pedido, List<ItemPedidoRequest> pedidos, List<Liberada> liberadas,
                                            Usuario usuario, List<String> preciosCambiados) {
        boolean esDueno = usuario.getRol() == Rol.DUENO;
        Set<String> claves = new HashSet<>();
        Set<Long> ids = new HashSet<>();
        for (ItemPedidoRequest r : pedidos) {
            if ((r.itemListaId() == null) == (r.productoStockId() == null)) {
                throw new ValidacionNegocioException("Cada línea tiene que ser de la lista de la semana o del depósito");
            }
            if (!claves.add(r.clave())) {
                throw new ValidacionNegocioException("Hay un producto repetido en el pedido");
            }
            if (r.bultos() == 0 && r.unidades() == 0) {
                throw new ValidacionNegocioException("Cada producto tiene que tener al menos un bulto o una unidad");
            }
            if (r.itemListaId() != null) ids.add(r.itemListaId());
        }
        Map<String, ItemPedido> existentes = pedido.getItems().stream()
                .collect(Collectors.toMap(ItemPedido::clave, Function.identity()));
        // Las líneas nuevas toman el precio con los márgenes especiales del cliente (si tiene).
        com.distribuidora.catalogo.MargenesCliente margenesCliente = margenClienteService.margenesDe(pedido.getCliente().getId());
        Map<Long, Oferta> ofertas = listaService.ofertas(ids, margenesCliente);
        Map<Long, Integer> stock = new HashMap<>();

        pedido.getItems().removeIf(i -> {
            boolean sale = !claves.contains(i.clave());
            if (sale && i.isDesdeStock()) stock.merge(i.getProducto().getId(), -i.getCantidadTotal(), Integer::sum);
            if (sale && !i.isDesdeStock()) liberadas.add(new Liberada(i, i.getCantidadTotal()));
            return sale;
        });
        for (ItemPedidoRequest r : pedidos) {
            ItemPedido linea = existentes.get(r.clave());
            int anterior = linea != null ? linea.getCantidadTotal() : 0;
            if (r.productoStockId() != null) {
                if (linea == null) {
                    StockService.PrecioStock p = stockService.precioDeVenta(r.productoStockId(), margenesCliente);
                    linea = new ItemPedido(pedido, p.producto(), p.presentacion(), p.unidadesPorBulto(), p.precioUnitario(),
                            p.costoUnitario());
                    pedido.getItems().add(linea);
                }
                linea.setCantidad(r.bultos(), r.unidades());
                precioEspecial(linea, r, esDueno, preciosCambiados);
                stock.merge(r.productoStockId(), linea.getCantidadTotal() - anterior, Integer::sum);
                continue;
            }
            if (linea == null) {
                Oferta oferta = ofertas.get(r.itemListaId());
                if (oferta == null) {
                    throw new RecursoNoEncontradoException("Producto de lista no encontrado: " + r.itemListaId());
                }
                if (!oferta.vigente()) {
                    throw new ValidacionNegocioException(
                            oferta.item().getProducto().getNombre() + " ya no está en la lista de la semana");
                }
                if (oferta.item().getLista().isPedidosCerrados()) {
                    throw new ValidacionNegocioException("La toma de pedidos de " + oferta.item().getLista().getProveedor().getNombre()
                            + " está cerrada: no se pueden agregar productos (" + oferta.item().getProducto().getNombre() + ")");
                }
                linea = new ItemPedido(pedido, oferta.item(), oferta.precio().precioUnitario());
                pedido.getItems().add(linea);
            } else if (linea.getItemLista().getLista().isPedidosCerrados()
                    && r.bultos() * linea.getUnidadesPorBulto() + r.unidades() > linea.getCantidadTotal()) {
                throw new ValidacionNegocioException("La toma de pedidos de " + linea.getItemLista().getLista().getProveedor().getNombre()
                        + " está cerrada: de " + linea.getDescripcion() + " solo se puede bajar la cantidad");
            }
            linea.setCantidad(r.bultos(), r.unidades());
            precioEspecial(linea, r, esDueno, preciosCambiados);
            if (linea.getCantidadTotal() < anterior) liberadas.add(new Liberada(linea, anterior - linea.getCantidadTotal()));
        }
        pedido.recalcularTotal();
        return stock;
    }

    /**
     * El dueño le puede poner a la línea un precio propio y/o un descuento, solo para este pedido. Un precio igual
     * al de lista cuenta como "sin precio propio". Lo que mande otro usuario se ignora (la línea queda como estaba).
     */
    private static void precioEspecial(ItemPedido linea, ItemPedidoRequest r, boolean esDueno, List<String> cambiados) {
        if (!esDueno) return;
        BigDecimal manual = r.precioUnitario() == null || r.precioUnitario().compareTo(linea.getPrecioLista()) == 0
                ? null : r.precioUnitario().setScale(2, RoundingMode.HALF_UP);
        BigDecimal descuento = r.descuentoPorcentaje() == null ? BigDecimal.ZERO : r.descuentoPorcentaje();
        boolean igualManual = manual == null ? linea.getPrecioManual() == null
                : linea.getPrecioManual() != null && manual.compareTo(linea.getPrecioManual()) == 0;
        if (igualManual && descuento.compareTo(linea.getDescuentoPorcentaje()) == 0) return;
        linea.aplicarPrecioEspecial(manual, descuento);
        cambiados.add(linea.getDescripcion() + " a $" + linea.getPrecioUnitario()
                + (manual != null ? " (lista $" + linea.getPrecioLista() + ")" : "")
                + (descuento.signum() > 0 ? " con " + descuento.stripTrailingZeros().toPlainString() + "% de descuento" : ""));
    }

    private static String preciosEspeciales(List<String> cambiados) {
        return cambiados.isEmpty() ? "" : ". Precio especial: " + String.join("; ", cambiados);
    }

    /** Unidades de una línea de lista que el pedido dejó de llevar. */
    private record Liberada(ItemPedido linea, int unidades) {
    }

    /**
     * Lo que se sacó de líneas de lista cuya mercadería ya llegó (compra recibida) está físicamente en el
     * depósito: entra al stock. Si todavía no llegó, no hace nada (en la recepción ya va a sobrar).
     */
    private void volverAlDeposito(Long pedidoId, List<Liberada> liberadas, String emailUsuario) {
        if (liberadas.isEmpty()) return;
        Set<Long> recibidos = new HashSet<>(pedidoRepository.itemsYaRecibidos(
                liberadas.stream().map(l -> l.linea().getItemLista().getId()).collect(Collectors.toSet())));
        for (Liberada l : liberadas) {
            ItemPedido i = l.linea();
            if (recibidos.contains(i.getItemLista().getId())) {
                stockService.ingresarDesdePedido(i.getProducto(), l.unidades(), i.getCostoUnitario(), i.getUnidadesPorBulto(),
                        i.getPresentacion(), pedidoId, emailUsuario);
            }
        }
    }

    /** Lo que el pedido se lleva del depósito sale del stock; lo que devuelve, vuelve. */
    private void moverStock(Long pedidoId, Map<Long, Integer> llevados, String emailUsuario) {
        // Primero las devoluciones, así un cambio de cantidad nunca choca con el límite.
        llevados.entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByValue())
                .forEach(e -> stockService.moverPorPedido(e.getKey(), -e.getValue(), pedidoId, emailUsuario));
    }

    private Pedido obtener(Long id) {
        return pedidoRepository.findConItems(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + id));
    }

    private Cliente clienteActivo(Long clienteId) {
        Cliente cliente = clienteService.obtener(clienteId);
        if (!cliente.isActivo()) {
            throw new ValidacionNegocioException("El cliente " + cliente.getNombre() + " está inactivo");
        }
        return cliente;
    }

    private static void exigirPendiente(Pedido pedido) {
        if (pedido.getEstado() != EstadoPedido.PENDIENTE) {
            throw new ConflictoException("El pedido ya está " + pedido.getEstado().name().toLowerCase());
        }
    }

    private static void verificarAcceso(Pedido pedido, Usuario usuario) {
        if (usuario.getRol() == Rol.VENDEDOR && !pedido.getVendedor().getId().equals(usuario.getId())) {
            throw new AccessDeniedException("El pedido es de otro vendedor");
        }
    }

    private Usuario usuario(String email) {
        return usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }

    private static String vacioANull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
