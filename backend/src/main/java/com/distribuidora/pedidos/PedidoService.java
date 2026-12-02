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
import com.distribuidora.pedidos.dto.ItemPedidoRequest;
import com.distribuidora.pedidos.dto.PedidoRequest;
import com.distribuidora.pedidos.dto.PedidoResponse;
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

    public PedidoService(PedidoRepository pedidoRepository, ClienteService clienteService, ListaService listaService,
                         UsuarioRepository usuarioRepository, AuditoriaService auditoriaService) {
        this.pedidoRepository = pedidoRepository;
        this.clienteService = clienteService;
        this.listaService = listaService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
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
        boolean verCostos = usuario.getRol() != Rol.VENDEDOR;
        return pedidos.stream().map(p -> PedidoResponse.resumen(p, cantidades.getOrDefault(p.getId(), 0L),
                verCostos ? costos.getOrDefault(p.getId(), BigDecimal.ZERO) : null)).toList();
    }

    @Transactional(readOnly = true)
    public PedidoResponse detalle(Long id, String emailUsuario) {
        Pedido pedido = obtener(id);
        verificarAcceso(pedido, usuario(emailUsuario));
        return PedidoResponse.detalle(pedido);
    }

    @Transactional
    public PedidoResponse crear(PedidoRequest request, String emailUsuario) {
        Usuario usuario = usuario(emailUsuario);
        Pedido pedido = new Pedido(clienteActivo(request.clienteId()), usuario);
        pedido.setObservaciones(vacioANull(request.observaciones()));
        aplicarItems(pedido, request.items());
        pedido = pedidoRepository.save(pedido);
        auditoriaService.registrar(emailUsuario, "Pedido", pedido.getId(), AccionAuditoria.CREAR,
                "Pedido de " + pedido.getCliente().getNombre() + " por $" + pedido.getTotal());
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
        aplicarItems(pedido, request.items());
        auditoriaService.registrar(emailUsuario, "Pedido", id, AccionAuditoria.ACTUALIZAR,
                "Pedido editado: $" + totalAnterior + " → $" + pedido.getTotal());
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
        auditoriaService.registrar(emailUsuario, "Pedido", id, AccionAuditoria.ACTUALIZAR, "Pedido cancelado");
        return PedidoResponse.detalle(pedido);
    }

    /**
     * Consolidado de la semana: por cada producto de las listas vigentes, cuántas unidades se pidieron
     * entre todos los pedidos (no cancelados) y cómo queda en bultos. Lo ven todos los vendedores,
     * para poder completar los bultos abiertos.
     */
    @Transactional(readOnly = true)
    public List<BultoConsolidado> bultosDeLaSemana() {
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
                            item.getLista().isPedidosCerrados());
                })
                .sorted(java.util.Comparator.comparing(BultoConsolidado::nombre))
                .toList();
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

    private void aplicarItems(Pedido pedido, List<ItemPedidoRequest> pedidos) {
        Set<Long> ids = new HashSet<>();
        for (ItemPedidoRequest r : pedidos) {
            if (!ids.add(r.itemListaId())) {
                throw new ValidacionNegocioException("Hay un producto repetido en el pedido");
            }
            if (r.bultos() == 0 && r.unidades() == 0) {
                throw new ValidacionNegocioException("Cada producto tiene que tener al menos un bulto o una unidad");
            }
        }
        Map<Long, ItemPedido> existentes = pedido.getItems().stream()
                .collect(Collectors.toMap(i -> i.getItemLista().getId(), Function.identity()));
        Map<Long, Oferta> ofertas = listaService.ofertas(ids);

        pedido.getItems().removeIf(i -> !ids.contains(i.getItemLista().getId()));
        for (ItemPedidoRequest r : pedidos) {
            ItemPedido linea = existentes.get(r.itemListaId());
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
        }
        pedido.recalcularTotal();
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
