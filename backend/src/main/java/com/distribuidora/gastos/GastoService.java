package com.distribuidora.gastos;

import com.distribuidora.cobros.CuentaDestino;
import com.distribuidora.cobros.CuentaDestinoService;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.gastos.dto.CategoriaGastoDto;
import com.distribuidora.gastos.dto.GastoRequest;
import com.distribuidora.gastos.dto.GastoResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public GastoService(GastoRepository gastoRepository, CategoriaGastoRepository categoriaRepository,
                        CuentaDestinoService cuentaService, UsuarioRepository usuarioRepository,
                        AuditoriaService auditoriaService) {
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
        auditoriaService.registrar(emailUsuario, "Gasto", gasto.getId(), AccionAuditoria.CREAR,
                gasto.getCategoria().getNombre() + ": " + gasto.getDescripcion() + " $" + gasto.getMonto());
        return GastoResponse.from(gasto);
    }

    @Transactional
    public GastoResponse actualizar(Long id, GastoRequest request, String emailUsuario) {
        Gasto gasto = obtener(id);
        if (gasto.isAnulado()) {
            throw new ConflictoException("El gasto está anulado");
        }
        String antes = gasto.getDescripcion() + " $" + gasto.getMonto();
        aplicar(gasto, request);
        auditoriaService.registrar(emailUsuario, "Gasto", id, AccionAuditoria.ACTUALIZAR,
                antes + " → " + gasto.getDescripcion() + " $" + gasto.getMonto());
        return GastoResponse.from(gasto);
    }

    @Transactional
    public GastoResponse anular(Long id, String motivo, String emailUsuario) {
        Gasto gasto = obtener(id);
        if (gasto.isAnulado()) {
            throw new ConflictoException("El gasto ya está anulado");
        }
        gasto.anular(motivo.trim());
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
        CategoriaGasto categoria = categoriaRepository.save(new CategoriaGasto(nombre));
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
    }

    private Gasto obtener(Long id) {
        return gastoRepository.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Gasto no encontrado: " + id));
    }

    private Usuario usuario(String email) {
        return usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }
}
