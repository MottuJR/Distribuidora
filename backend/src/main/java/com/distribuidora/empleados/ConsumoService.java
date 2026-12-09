package com.distribuidora.empleados;

import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.Rol;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.empleados.dto.ConsumoRequest;
import com.distribuidora.empleados.dto.ConsumoResponse;
import com.distribuidora.gastos.DescuentoConsumos;
import com.distribuidora.stock.StockService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;

/**
 * Lo que los empleados sacan del depósito. Sale del stock al registrarlo y queda pendiente hasta que
 * el dueño decide: se le descuenta en un pago (sueldo o adelanto) o se le bonifica (cuenta como gasto).
 */
@Service
public class ConsumoService implements DescuentoConsumos {

    private final ConsumoEmpleadoRepository consumoRepository;
    private final StockService stockService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    public ConsumoService(ConsumoEmpleadoRepository consumoRepository, StockService stockService,
                          UsuarioRepository usuarioRepository, AuditoriaService auditoriaService) {
        this.consumoRepository = consumoRepository;
        this.stockService = stockService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public List<ConsumoResponse> deEmpleado(Long empleadoId) {
        return consumoRepository.findDeEmpleado(empleadoId).stream().map(ConsumoResponse::from).toList();
    }

    @Transactional
    public ConsumoResponse registrar(Long empleadoId, ConsumoRequest request, String emailUsuario) {
        Usuario empleado = empleado(empleadoId);
        LocalDate fecha = request.fecha() != null ? request.fecha() : LocalDate.now();
        if (fecha.isAfter(LocalDate.now().plusDays(1))) {
            throw new ValidacionNegocioException("La fecha no puede ser futura");
        }
        StockService.PrecioStock enDeposito = stockService.precioDeVenta(request.productoId(), com.distribuidora.catalogo.MargenesCliente.NINGUNO);
        ConsumoEmpleado consumo = consumoRepository.save(new ConsumoEmpleado(empleado, enDeposito.producto(), fecha,
                request.cantidad(), enDeposito.costoUnitario(), empleado.getMargenConsumo(), usuario(emailUsuario)));
        stockService.moverPorConsumo(request.productoId(), -request.cantidad(), consumo.getId(),
                "Lo sacó " + empleado.getNombre(), emailUsuario);
        auditoriaService.registrar(emailUsuario, "ConsumoEmpleado", consumo.getId(), AccionAuditoria.CREAR,
                empleado.getNombre() + " sacó " + request.cantidad() + " u. de " + consumo.getProducto().getNombre()
                        + " ($" + consumo.getTotal() + ")");
        return ConsumoResponse.from(consumo);
    }

    /** Lo que hay en el depósito, con lo que le sale a este empleado cada unidad (costo + su margen de consumo). */
    @Transactional(readOnly = true)
    public java.util.List<com.distribuidora.empleados.dto.ProductoParaSacar> paraSacar(String email) {
        Usuario yo = usuarioPorEmail(email);
        java.math.BigDecimal factor = java.math.BigDecimal.valueOf(100).add(yo.getMargenConsumo());
        return stockService.disponibles(true, com.distribuidora.catalogo.MargenesCliente.NINGUNO).stream()
                .map(s -> new com.distribuidora.empleados.dto.ProductoParaSacar(s.productoId(), s.codigoBarras(), s.nombre(),
                        s.presentacion(), s.cantidad(),
                        s.costoUnitario().multiply(factor).divide(java.math.BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP)))
                .toList();
    }

    /** El empleado se anota a sí mismo lo que sacó (hoy). */
    @Transactional
    public ConsumoResponse registrarMio(String email, ConsumoRequest request) {
        Usuario yo = usuarioPorEmail(email);
        return registrar(yo.getId(), new ConsumoRequest(request.productoId(), request.cantidad(), null), email);
    }

    private Usuario usuarioPorEmail(String email) {
        return usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }

    /** Fue un error: la mercadería vuelve al depósito. Solo si todavía está pendiente. */
    @Transactional
    public ConsumoResponse anular(Long id, String motivo, String emailUsuario) {
        if (motivo == null || motivo.isBlank()) {
            throw new ValidacionNegocioException("Contá por qué se anula");
        }
        ConsumoEmpleado consumo = pendiente(id);
        consumo.anular(LocalDate.now(), usuario(emailUsuario), motivo.trim());
        stockService.moverPorConsumo(consumo.getProducto().getId(), consumo.getCantidad(), id,
                "Anulado lo que sacó " + consumo.getEmpleado().getNombre(), emailUsuario);
        auditoriaService.registrar(emailUsuario, "ConsumoEmpleado", id, AccionAuditoria.ACTUALIZAR,
                "Anulado (" + consumo.getProducto().getNombre() + ", volvió al depósito): " + motivo.trim());
        return ConsumoResponse.from(consumo);
    }

    /** El dueño se lo regala: deja de deberse y cuenta como gasto (al costo). */
    @Transactional
    public ConsumoResponse bonificar(Long id, String motivo, String emailUsuario) {
        ConsumoEmpleado consumo = pendiente(id);
        String m = motivo == null || motivo.isBlank() ? null : motivo.trim();
        consumo.bonificar(LocalDate.now(), usuario(emailUsuario), m);
        auditoriaService.registrar(emailUsuario, "ConsumoEmpleado", id, AccionAuditoria.ACTUALIZAR,
                "Bonificado a " + consumo.getEmpleado().getNombre() + ": " + consumo.getProducto().getNombre()
                        + " $" + consumo.getTotal() + (m != null ? " (" + m + ")" : ""));
        return ConsumoResponse.from(consumo);
    }

    @Override
    @Transactional
    public BigDecimal descontar(Long gastoId, Long empleadoId, List<Long> consumoIds, String emailUsuario) {
        var ids = new HashSet<>(consumoIds);
        List<ConsumoEmpleado> consumos = consumoRepository.findByIds(ids);
        if (consumos.size() != ids.size()) {
            throw new RecursoNoEncontradoException("Alguno de los consumos no existe");
        }
        Usuario por = usuario(emailUsuario);
        BigDecimal total = BigDecimal.ZERO;
        for (ConsumoEmpleado c : consumos) {
            if (!c.getEmpleado().getId().equals(empleadoId)) {
                throw new ValidacionNegocioException("Ese consumo es de otro empleado");
            }
            if (c.getEstado() != EstadoConsumo.PENDIENTE) {
                throw new ConflictoException("El consumo de " + c.getProducto().getNombre() + " ya no está pendiente");
            }
            c.descontar(gastoId, LocalDate.now(), por);
            total = total.add(c.getTotal());
        }
        return total;
    }

    @Override
    @Transactional
    public void liberar(Long gastoId, String emailUsuario) {
        consumoRepository.findByGastoId(gastoId).forEach(ConsumoEmpleado::volverAPendiente);
    }

    private ConsumoEmpleado pendiente(Long id) {
        ConsumoEmpleado consumo = consumoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Consumo no encontrado: " + id));
        if (consumo.getEstado() != EstadoConsumo.PENDIENTE) {
            throw new ConflictoException("El consumo ya está " + consumo.getEstado().name().toLowerCase());
        }
        return consumo;
    }

    Usuario empleado(Long id) {
        Usuario empleado = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado: " + id));
        if (empleado.getRol() == Rol.CLIENTE) {
            throw new ValidacionNegocioException(empleado.getNombre() + " no es empleado");
        }
        return empleado;
    }

    private Usuario usuario(String email) {
        return usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }
}
