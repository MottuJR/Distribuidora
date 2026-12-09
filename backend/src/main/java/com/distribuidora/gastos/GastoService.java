package com.distribuidora.gastos;

import com.distribuidora.cobros.CobroService;
import com.distribuidora.cobros.CuentaDestino;
import com.distribuidora.cobros.CuentaDestinoService;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.Rol;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.gastos.dto.CategoriaGastoDto;
import com.distribuidora.gastos.dto.GastoRequest;
import com.distribuidora.gastos.dto.GastoResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Gastos del negocio, por categoría. Solo el dueño. */
@Service
public class GastoService {

    private final GastoRepository gastoRepository;
    private final CategoriaGastoRepository categoriaRepository;
    private final CuentaDestinoService cuentaService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final DescuentoConsumos descuentoConsumos;
    private final CobroService cobroService;

    public GastoService(GastoRepository gastoRepository, CategoriaGastoRepository categoriaRepository,
                        CuentaDestinoService cuentaService, UsuarioRepository usuarioRepository,
                        AuditoriaService auditoriaService, DescuentoConsumos descuentoConsumos,
                        CobroService cobroService) {
        this.descuentoConsumos = descuentoConsumos;
        this.cobroService = cobroService;
        this.gastoRepository = gastoRepository;
        this.categoriaRepository = categoriaRepository;
        this.cuentaService = cuentaService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public List<GastoResponse> buscar(LocalDate desde, LocalDate hasta, Long categoriaId) {
        if (desde.isAfter(hasta)) {
            throw new ValidacionNegocioException("La fecha desde es posterior a la fecha hasta");
        }
        return gastoRepository.buscar(desde, hasta, categoriaId).stream().map(GastoResponse::from).toList();
    }

    @Transactional
    public GastoResponse crear(GastoRequest request, String emailUsuario) {
        Gasto gasto = new Gasto(usuario(emailUsuario));
        aplicar(gasto, request);
        gasto = gastoRepository.save(gasto);
        String detalle = gasto.getCategoria().getNombre() + ": " + gasto.getDescripcion() + " $" + gasto.getMonto();
        if (gasto.getEmpleado() != null && request.consumoIds() != null && !request.consumoIds().isEmpty()) {
            BigDecimal descuento = descuentoConsumos.descontar(gasto.getId(), gasto.getEmpleado().getId(),
                    request.consumoIds(), emailUsuario);
            if (descuento.compareTo(gasto.getMonto()) > 0) {
                throw new ValidacionNegocioException("Lo que se descuenta ($" + descuento
                        + ") es más que el pago ($" + gasto.getMonto() + ")");
            }
            gasto.setDescuentoConsumos(descuento);
            detalle += " (descontado $" + descuento + " de consumos)";
        }
        auditoriaService.registrar(emailUsuario, "Gasto", gasto.getId(), AccionAuditoria.CREAR, detalle);
        return GastoResponse.from(gasto);
    }

    @Transactional
    public GastoResponse actualizar(Long id, GastoRequest request, String emailUsuario) {
        Gasto gasto = obtener(id);
        if (gasto.isAnulado()) {
            throw new ConflictoException("El gasto está anulado");
        }
        String antes = gasto.getDescripcion() + " $" + gasto.getMonto();
        Long empleadoAntes = gasto.getEmpleado() != null ? gasto.getEmpleado().getId() : null;
        aplicar(gasto, request);
        if (gasto.getDescuentoConsumos().signum() > 0) {
            Long empleadoAhora = gasto.getEmpleado() != null ? gasto.getEmpleado().getId() : null;
            if (!java.util.Objects.equals(empleadoAntes, empleadoAhora)) {
                throw new ConflictoException("Este pago tiene consumos descontados: no se puede cambiar el empleado. Anulalo y cargalo de nuevo");
            }
            if (gasto.getMonto().compareTo(gasto.getDescuentoConsumos()) < 0) {
                throw new ValidacionNegocioException("El pago no puede ser menor a lo descontado ($"
                        + gasto.getDescuentoConsumos() + ")");
            }
        }
        auditoriaService.registrar(emailUsuario, "Gasto", id, AccionAuditoria.ACTUALIZAR,
                antes + " → " + gasto.getDescripcion() + " $" + gasto.getMonto());
        return GastoResponse.from(gasto);
    }

    /** Adjunta (o reemplaza) el comprobante de un gasto o sueldo pagado por transferencia. */
    @Transactional
    public GastoResponse adjuntarComprobante(Long id, MultipartFile archivo, String emailUsuario) {
        Gasto gasto = obtener(id);
        if (gasto.getMedio() != MedioGasto.TRANSFERENCIA) {
            throw new ValidacionNegocioException("Solo los pagos por transferencia llevan comprobante");
        }
        gasto.setComprobanteId(cobroService.guardarComprobante(archivo));
        auditoriaService.registrar(emailUsuario, "Gasto", id, AccionAuditoria.ACTUALIZAR,
                "Comprobante adjuntado (" + gasto.getDescripcion() + " $" + gasto.getMonto() + ")");
        return GastoResponse.from(gasto);
    }

    @Transactional
    public GastoResponse anular(Long id, String motivo, String emailUsuario) {
        Gasto gasto = obtener(id);
        if (gasto.isAnulado()) {
            throw new ConflictoException("El gasto ya está anulado");
        }
        gasto.anular(motivo.trim());
        if (gasto.getDescuentoConsumos().signum() > 0) {
            descuentoConsumos.liberar(id, emailUsuario);
        }
        auditoriaService.registrar(emailUsuario, "Gasto", id, AccionAuditoria.ACTUALIZAR,
                "Gasto anulado (" + gasto.getDescripcion() + " $" + gasto.getMonto() + "): " + motivo.trim());
        return GastoResponse.from(gasto);
    }

    @Transactional(readOnly = true)
    public List<CategoriaGastoDto> categorias() {
        return categoriaRepository.findAllByOrderByNombreAsc().stream().map(CategoriaGastoDto::from).toList();
    }

    @Transactional
    public CategoriaGastoDto crearCategoria(CategoriaGastoDto dto, String emailUsuario) {
        String nombre = dto.nombre().trim();
        if (categoriaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictoException("Ya existe la categoría " + nombre);
        }
        CategoriaGasto nueva = new CategoriaGasto(nombre);
        nueva.setEsSueldo(Boolean.TRUE.equals(dto.esSueldo()));
        CategoriaGasto categoria = categoriaRepository.save(nueva);
        auditoriaService.registrar(emailUsuario, "CategoriaGasto", categoria.getId(), AccionAuditoria.CREAR, nombre);
        return CategoriaGastoDto.from(categoria);
    }

    @Transactional
    public CategoriaGastoDto actualizarCategoria(Long id, CategoriaGastoDto dto, String emailUsuario) {
        CategoriaGasto categoria = categoriaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría no encontrada: " + id));
        String nombre = dto.nombre().trim();
        if (!categoria.getNombre().equalsIgnoreCase(nombre) && categoriaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictoException("Ya existe la categoría " + nombre);
        }
        categoria.setNombre(nombre);
        if (dto.activa() != null) categoria.setActiva(dto.activa());
        if (dto.esSueldo() != null) categoria.setEsSueldo(dto.esSueldo());
        auditoriaService.registrar(emailUsuario, "CategoriaGasto", id, AccionAuditoria.ACTUALIZAR, nombre);
        return CategoriaGastoDto.from(categoria);
    }

    private void aplicar(Gasto gasto, GastoRequest r) {
        CategoriaGasto categoria = categoriaRepository.findById(r.categoriaId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría no encontrada: " + r.categoriaId()));
        if (!categoria.isActiva() && (gasto.getCategoria() == null || !gasto.getCategoria().getId().equals(categoria.getId()))) {
            throw new ValidacionNegocioException("La categoría " + categoria.getNombre() + " está desactivada");
        }
        if (r.fecha().isAfter(LocalDate.now().plusDays(1))) {
            throw new ValidacionNegocioException("La fecha del gasto no puede ser futura");
        }
        CuentaDestino cuenta = r.medio() == MedioGasto.TRANSFERENCIA && r.cuentaId() != null ? cuentaService.obtener(r.cuentaId()) : null;
        gasto.actualizar(r.fecha(), categoria, r.descripcion().trim(), r.monto(), r.medio(), cuenta);
        if (categoria.isEsSueldo()) {
            if (r.empleadoId() == null || r.tipoPago() == null) {
                throw new ValidacionNegocioException("Elegí a qué empleado se le pagó y si es sueldo o adelanto");
            }
            gasto.asignarEmpleado(empleado(r.empleadoId()), r.tipoPago());
        } else {
            gasto.asignarEmpleado(null, null);
        }
    }

    /** Sueldos y adelantos que se le pagaron a un empleado (incluye los anulados, marcados). */
    @Transactional(readOnly = true)
    public List<GastoResponse> pagosDeEmpleado(Long empleadoId) {
        return gastoRepository.findPagosDeEmpleado(empleadoId).stream().map(GastoResponse::from).toList();
    }

    private Usuario empleado(Long id) {
        Usuario empleado = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado: " + id));
        if (empleado.getRol() == Rol.CLIENTE) {
            throw new ValidacionNegocioException(empleado.getNombre() + " no es empleado");
        }
        return empleado;
    }

    private Gasto obtener(Long id) {
        return gastoRepository.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Gasto no encontrado: " + id));
    }

    private Usuario usuario(String email) {
        return usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }
}
