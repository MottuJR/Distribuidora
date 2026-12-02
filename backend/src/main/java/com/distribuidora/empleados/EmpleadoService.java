package com.distribuidora.empleados;

import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.usuario.Rol;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.empleados.dto.ConsumoResponse;
import com.distribuidora.empleados.dto.CuentaEmpleado;
import com.distribuidora.empleados.dto.EmpleadoResponse;
import com.distribuidora.gastos.GastoService;
import com.distribuidora.gastos.TipoPago;
import com.distribuidora.gastos.dto.GastoResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Los empleados (usuarios que no son clientes): lo que se les pagó, lo que sacaron y lo que deben. */
@Service
public class EmpleadoService {

    private final UsuarioRepository usuarioRepository;
    private final ConsumoEmpleadoRepository consumoRepository;
    private final ConsumoService consumoService;
    private final GastoService gastoService;
    private final AuditoriaService auditoriaService;

    public EmpleadoService(UsuarioRepository usuarioRepository, ConsumoEmpleadoRepository consumoRepository,
                           ConsumoService consumoService, GastoService gastoService, AuditoriaService auditoriaService) {
        this.usuarioRepository = usuarioRepository;
        this.consumoRepository = consumoRepository;
        this.consumoService = consumoService;
        this.gastoService = gastoService;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public List<EmpleadoResponse> listar() {
        Map<Long, Object[]> pendientes = new HashMap<>();
        consumoRepository.pendientesPorEmpleado().forEach(f -> pendientes.put((Long) f[0], f));
        return usuarioRepository.findAll().stream()
                .filter(u -> u.getRol() != Rol.CLIENTE)
                .sorted(Comparator.comparing(Usuario::isActivo).reversed().thenComparing(Usuario::getNombre))
                .map(u -> response(u, pendientes.get(u.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public CuentaEmpleado cuenta(Long empleadoId) {
        Usuario empleado = consumoService.empleado(empleadoId);
        List<GastoResponse> pagos = gastoService.pagosDeEmpleado(empleadoId);
        List<ConsumoResponse> consumos = consumoService.deEmpleado(empleadoId);
        long cantidad = consumos.stream().filter(c -> c.estado() == EstadoConsumo.PENDIENTE).count();
        BigDecimal pendiente = consumos.stream().filter(c -> c.estado() == EstadoConsumo.PENDIENTE)
                .map(ConsumoResponse::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        YearMonth mes = YearMonth.now();
        BigDecimal sueldos = sumarPagos(pagos, mes, TipoPago.SUELDO);
        BigDecimal adelantos = sumarPagos(pagos, mes, TipoPago.ADELANTO);
        BigDecimal consumido = consumos.stream()
                .filter(c -> c.estado() != EstadoConsumo.ANULADO && YearMonth.from(c.fecha()).equals(mes))
                .map(ConsumoResponse::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CuentaEmpleado(response(empleado, new Object[]{empleadoId, cantidad, pendiente}), pagos, consumos,
                sueldos.add(adelantos), adelantos, consumido);
    }

    @Transactional(readOnly = true)
    public CuentaEmpleado miCuenta(String email) {
        Usuario yo = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
        return cuenta(yo.getId());
    }

    @Transactional
    public EmpleadoResponse actualizarMargen(Long empleadoId, BigDecimal margen, String emailUsuario) {
        Usuario empleado = consumoService.empleado(empleadoId);
        BigDecimal antes = empleado.getMargenConsumo();
        empleado.setMargenConsumo(margen);
        auditoriaService.registrar(emailUsuario, "Usuario", empleadoId, AccionAuditoria.ACTUALIZAR,
                "Margen sobre lo que saca " + empleado.getNombre() + ": " + antes + "% → " + margen + "%");
        return listar().stream().filter(e -> e.id().equals(empleadoId)).findFirst().orElseThrow();
    }

    private static BigDecimal sumarPagos(List<GastoResponse> pagos, YearMonth mes, TipoPago tipo) {
        return pagos.stream()
                .filter(p -> !p.anulado() && p.tipoPago() == tipo && YearMonth.from(p.fecha()).equals(mes))
                .map(GastoResponse::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static EmpleadoResponse response(Usuario u, Object[] pendiente) {
        return new EmpleadoResponse(u.getId(), u.getNombre(), u.getRol(), u.isActivo(), u.getMargenConsumo(),
                pendiente != null ? ((Number) pendiente[1]).longValue() : 0,
                pendiente != null && pendiente[2] != null ? (BigDecimal) pendiente[2] : BigDecimal.ZERO);
    }

}
