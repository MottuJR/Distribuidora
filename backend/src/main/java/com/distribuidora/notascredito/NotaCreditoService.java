package com.distribuidora.notascredito;

import com.distribuidora.clientes.Cliente;
import com.distribuidora.clientes.ClienteService;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.notascredito.dto.ItemNotaCreditoRequest;
import com.distribuidora.notascredito.dto.LineaAcreditable;
import com.distribuidora.notascredito.dto.NotaCreditoRequest;
import com.distribuidora.notascredito.dto.NotaCreditoResponse;
import com.distribuidora.pedidos.EstadoPedido;
import com.distribuidora.pedidos.ItemPedido;
import com.distribuidora.pedidos.Pedido;
import com.distribuidora.pedidos.PedidoRepository;
import com.distribuidora.stock.StockService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class NotaCreditoService {

    private final NotaCreditoRepository repository;
    private final PedidoRepository pedidoRepository;
    private final ClienteService clienteService;
    private final UsuarioRepository usuarioRepository;
    private final StockService stockService;
    private final AuditoriaService auditoriaService;

    public NotaCreditoService(NotaCreditoRepository repository, PedidoRepository pedidoRepository,
                              ClienteService clienteService, UsuarioRepository usuarioRepository,
                              StockService stockService, AuditoriaService auditoriaService) {
        this.repository = repository;
        this.pedidoRepository = pedidoRepository;
        this.clienteService = clienteService;
        this.usuarioRepository = usuarioRepository;
        this.stockService = stockService;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public List<NotaCreditoResponse> deCliente(Long clienteId) {
        return repository.findDeCliente(clienteId).stream()
                .map(n -> detalle(n.getId())).toList();
    }

    @Transactional(readOnly = true)
    public NotaCreditoResponse detalle(Long id) {
        return NotaCreditoResponse.from(obtener(id));
    }

    /** Lo que se puede devolver de un pedido entregado: lo vendido menos lo que ya tienen otras notas vigentes. */
    @Transactional(readOnly = true)
    public List<LineaAcreditable> acreditable(Long pedidoId) {
        Pedido pedido = pedidoEntregado(pedidoId);
        Map<String, Integer> devueltas = devueltas(pedidoId);
        return pedido.getItems().stream()
                .map(l -> new LineaAcreditable(l.clave(), l.getDescripcion(), l.getPresentacion(), l.getCantidadTotal(),
                        l.getCantidadTotal() - devueltas.getOrDefault(l.clave(), 0), l.getPrecioUnitario()))
                .toList();
    }

    @Transactional
    public NotaCreditoResponse crear(NotaCreditoRequest request, String emailUsuario) {
        Usuario usuario = usuario(emailUsuario);
        Cliente cliente = clienteService.obtener(request.clienteId());
        BigDecimal montoLibre = request.montoLibre() == null ? BigDecimal.ZERO : request.montoLibre();
        List<ItemNotaCreditoRequest> pedidos = request.items() == null ? List.of() : request.items();
        if (!pedidos.isEmpty() && request.pedidoId() == null) {
            throw new ValidacionNegocioException("Los productos devueltos tienen que ser de un pedido");
        }
        NotaCredito nota = new NotaCredito(cliente, request.pedidoId(), request.motivo(), vacioANull(request.detalle()),
                montoLibre, usuario);
        if (request.pedidoId() != null) {
            Pedido pedido = pedidoEntregado(request.pedidoId());
            if (!pedido.getCliente().getId().equals(cliente.getId())) {
                throw new ValidacionNegocioException("El pedido N° " + pedido.getId() + " es de otro cliente");
            }
            Map<String, Integer> devueltas = devueltas(pedido.getId());
            Set<String> vistas = new HashSet<>();
            for (ItemNotaCreditoRequest r : pedidos) {
                if (!vistas.add(r.clave())) throw new ValidacionNegocioException("Hay un producto repetido en la nota");
                ItemPedido linea = pedido.getItems().stream().filter(i -> i.clave().equals(r.clave())).findFirst()
                        .orElseThrow(() -> new ValidacionNegocioException("El pedido no tiene ese producto"));
                int disponibles = linea.getCantidadTotal() - devueltas.getOrDefault(r.clave(), 0);
                if (r.unidades() > disponibles) {
                    throw new ValidacionNegocioException("De " + linea.getDescripcion() + " se pueden devolver "
                            + disponibles + " u. (se vendieron " + linea.getCantidadTotal() + ")");
                }
                nota.agregar(new ItemNotaCredito(nota, linea, r.unidades(), r.destino()));
            }
        }
        nota.calcularTotal();
        if (nota.getTotal().signum() <= 0) {
            throw new ValidacionNegocioException("La nota tiene que tener productos o un monto");
        }
        nota = repository.save(nota);
        for (ItemNotaCredito item : nota.getItems()) {
            if (item.getDestino() == DestinoDevolucion.DEPOSITO) {
                stockService.moverPorDevolucion(item.getProducto(), item.getUnidades(), item.getCostoUnitario(),
                        item.getUnidadesPorBulto(), item.getPresentacion(), nota.getPedidoId(),
                        "Nota de crédito N° " + nota.getId(), emailUsuario);
            }
        }
        auditoriaService.registrar(emailUsuario, "NotaCredito", nota.getId(), AccionAuditoria.CREAR,
                "Nota de crédito a " + cliente.getNombre() + " por $" + nota.getTotal() + " (" + nota.getMotivo().etiqueta()
                        + (nota.getPedidoId() != null ? ", pedido N° " + nota.getPedidoId() : "") + ")");
        return NotaCreditoResponse.from(nota);
    }

    /** Se anula (no se borra): deja de bajar la cuenta y lo que volvió al depósito sale de nuevo. */
    @Transactional
    public NotaCreditoResponse anular(Long id, String motivo, String emailUsuario) {
        if (motivo == null || motivo.isBlank()) throw new ValidacionNegocioException("Contá por qué se anula");
        NotaCredito nota = obtener(id);
        if (nota.isAnulada()) throw new ConflictoException("La nota de crédito N° " + id + " ya está anulada");
        for (ItemNotaCredito item : nota.getItems()) {
            if (item.getDestino() == DestinoDevolucion.DEPOSITO) {
                stockService.moverPorDevolucion(item.getProducto(), -item.getUnidades(), item.getCostoUnitario(),
                        item.getUnidadesPorBulto(), item.getPresentacion(), nota.getPedidoId(),
                        "Anulada la nota de crédito N° " + id, emailUsuario);
            }
        }
        nota.anular(motivo.trim(), usuario(emailUsuario));
        auditoriaService.registrar(emailUsuario, "NotaCredito", id, AccionAuditoria.ACTUALIZAR,
                "Anulada (" + motivo.trim() + ")");
        return NotaCreditoResponse.from(nota);
    }

    private Map<String, Integer> devueltas(Long pedidoId) {
        Map<String, Integer> devueltas = new HashMap<>();
        for (NotaCredito n : repository.findVigentesDePedido(pedidoId)) {
            for (ItemNotaCredito i : n.getItems()) devueltas.merge(i.getClave(), i.getUnidades(), Integer::sum);
        }
        return devueltas;
    }

    private Pedido pedidoEntregado(Long pedidoId) {
        Pedido pedido = pedidoRepository.findConItems(pedidoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + pedidoId));
        if (pedido.getEstado() != EstadoPedido.ENTREGADO) {
            throw new ValidacionNegocioException("La nota de crédito es para pedidos entregados (el N° " + pedidoId
                    + " está " + pedido.getEstado().name().toLowerCase() + ")");
        }
        return pedido;
    }

    private NotaCredito obtener(Long id) {
        return repository.findCompleta(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Nota de crédito no encontrada: " + id));
    }

    private Usuario usuario(String email) {
        return usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }

    private static String vacioANull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
