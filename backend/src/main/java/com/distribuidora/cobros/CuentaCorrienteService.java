package com.distribuidora.cobros;

import com.distribuidora.cobros.dto.CuentaCorrienteResponse;
import com.distribuidora.cobros.dto.MovimientoCuentaResponse;
import com.distribuidora.cobros.dto.SaldoClienteResponse;
import com.distribuidora.notascredito.NotaCredito;
import com.distribuidora.notascredito.NotaCreditoRepository;
import com.distribuidora.pedidos.Pedido;
import com.distribuidora.pedidos.PedidoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cuenta corriente de cada cliente, calculada al vuelo (no se persiste):
 * saldo = pedidos entregados - cobros no anulados - notas de crédito vigentes. Lo anulado se lista igual, marcado, sin contar.
 */
@Service
public class CuentaCorrienteService {

    private final PedidoService pedidoService;
    private final CobroRepository cobroRepository;
    private final NotaCreditoRepository notaCreditoRepository;

    public CuentaCorrienteService(PedidoService pedidoService, CobroRepository cobroRepository,
                                  NotaCreditoRepository notaCreditoRepository) {
        this.pedidoService = pedidoService;
        this.cobroRepository = cobroRepository;
        this.notaCreditoRepository = notaCreditoRepository;
    }

    /** Saldo de cada cliente que tenga algún pedido entregado o cobro. */
    @Transactional(readOnly = true)
    public List<SaldoClienteResponse> saldos() {
        Map<Long, BigDecimal> entregado = pedidoService.totalEntregadoPorCliente();
        Map<Long, BigDecimal> cobrado = new HashMap<>();
        for (Object[] fila : cobroRepository.totalCobradoPorCliente()) {
            cobrado.put((Long) fila[0], (BigDecimal) fila[1]);
        }
        Map<Long, BigDecimal> notas = new HashMap<>();
        for (Object[] fila : notaCreditoRepository.totalPorCliente()) {
            notas.put((Long) fila[0], (BigDecimal) fila[1]);
        }
        Set<Long> clientes = new HashSet<>(entregado.keySet());
        clientes.addAll(cobrado.keySet());
        clientes.addAll(notas.keySet());
        return clientes.stream()
                .map(id -> saldo(id, entregado.getOrDefault(id, BigDecimal.ZERO), cobrado.getOrDefault(id, BigDecimal.ZERO),
                        notas.getOrDefault(id, BigDecimal.ZERO)))
                .toList();
    }

    @Transactional(readOnly = true)
    public CuentaCorrienteResponse deCliente(Long clienteId) {
        record Fila(Instant fecha, String tipo, Long id, String descripcion, BigDecimal debe, BigDecimal haber, String usuario,
                    boolean anulado, String motivo) {
        }
        List<Fila> filas = new ArrayList<>();
        for (Pedido p : pedidoService.entregadosDeCliente(clienteId)) {
            filas.add(new Fila(p.getFechaEntrega() != null ? p.getFechaEntrega() : p.getFecha(), "PEDIDO", p.getId(),
                    "Pedido N° " + p.getId() + " entregado", p.getTotal(), BigDecimal.ZERO, p.getVendedor().getNombre(), false, null));
        }
        for (Cobro c : cobroRepository.buscar(clienteId, Instant.EPOCH, Instant.now().plusSeconds(86_400))) {
            // Lo vigente en una fila; cada parte anulada en otra, tachada y sin contar, con su monto y motivo.
            if (!c.isAnulado()) {
                filas.add(new Fila(c.getFecha(), "COBRO", c.getId(), "Cobro N° " + c.getId() + descripcionMedios(c),
                        BigDecimal.ZERO, c.getTotal(), c.getUsuario().getNombre(), false, null));
            }
            for (MedioCobro m : c.getMedios()) {
                if (m.isAnulado()) {
                    filas.add(new Fila(c.getFecha(), "COBRO", c.getId(), "Cobro N° " + c.getId() + " (" + medio(m) + ")",
                            BigDecimal.ZERO, m.getMonto(), c.getUsuario().getNombre(), true,
                            (m.getAnuladoPor() != null ? "Anuló " + m.getAnuladoPor().getNombre() + ": " : "") + m.getMotivoAnulacion()));
                }
            }
        }
        for (NotaCredito n : notaCreditoRepository.findDeCliente(clienteId)) {
            String descripcion = "Nota de crédito N° " + n.getId() + " (" + n.getMotivo().etiqueta().toLowerCase()
                    + (n.getPedidoId() != null ? ", pedido N° " + n.getPedidoId() : "") + ")";
            filas.add(new Fila(n.getFecha(), "NOTA_CREDITO", n.getId(), descripcion, BigDecimal.ZERO, n.getTotal(),
                    n.getUsuario().getNombre(), n.isAnulada(), n.isAnulada()
                    ? (n.getAnuladaPor() != null ? "Anuló " + n.getAnuladaPor().getNombre() + ": " : "") + n.getMotivoAnulacion()
                    : null));
        }
        filas.sort(Comparator.comparing(Fila::fecha));

        List<MovimientoCuentaResponse> movimientos = new ArrayList<>();
        BigDecimal saldo = BigDecimal.ZERO;
        BigDecimal entregado = BigDecimal.ZERO;
        BigDecimal cobrado = BigDecimal.ZERO;
        BigDecimal notas = BigDecimal.ZERO;
        for (Fila f : filas) {
            if (!f.anulado()) {
                saldo = saldo.add(f.debe()).subtract(f.haber());
                entregado = entregado.add(f.debe());
                if (f.tipo().equals("NOTA_CREDITO")) notas = notas.add(f.haber());
                else cobrado = cobrado.add(f.haber());
            }
            movimientos.add(new MovimientoCuentaResponse(f.fecha(), f.tipo(), f.id(), f.descripcion(), f.debe(), f.haber(), saldo, f.usuario(),
                    f.anulado(), f.motivo()));
        }
        return new CuentaCorrienteResponse(saldo(clienteId, entregado, cobrado, notas), movimientos.reversed());
    }

    private static String medio(MedioCobro m) {
        return m.getTipo() == TipoMedio.EFECTIVO ? "efectivo" : "transf. " + m.getCuentaDestino().getNombre();
    }

    /** Las partes vigentes del cobro. */
    private static String descripcionMedios(Cobro c) {
        List<String> partes = new ArrayList<>();
        for (MedioCobro m : c.getMedios()) {
            if (!m.isAnulado()) partes.add(medio(m));
        }
        return partes.isEmpty() ? "" : " (" + String.join(" + ", partes) + ")";
    }

    private static SaldoClienteResponse saldo(Long clienteId, BigDecimal entregado, BigDecimal cobrado, BigDecimal notas) {
        return new SaldoClienteResponse(clienteId, entregado, cobrado, notas, entregado.subtract(cobrado).subtract(notas));
    }
}
