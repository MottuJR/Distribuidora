package com.distribuidora.compras;

import com.distribuidora.compras.dto.NotaCreditoProveedorResponse;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Notas de crédito de proveedores: lo que cobraron en el remito y no mandaron. Se arman solas con lo que el dueño
 * marca en la recepción y él las aplica en otra compra al mismo proveedor (se restan de lo que hay que pagarle).
 */
@Service
public class NotaCreditoProveedorService {

    private final NotaCreditoProveedorRepository repository;
    private final CompraRepository compraRepository;
    private final AuditoriaService auditoriaService;

    public NotaCreditoProveedorService(NotaCreditoProveedorRepository repository, CompraRepository compraRepository,
                                       AuditoriaService auditoriaService) {
        this.repository = repository;
        this.compraRepository = compraRepository;
        this.auditoriaService = auditoriaService;
    }

    /** Antes de cambiar lo marcado en una compra: si su nota ya se descontó en otra compra, no se toca. */
    @Transactional(readOnly = true)
    public void exigirNoAplicada(Long compraId) {
        repository.findByCompraId(compraId).filter(n -> n.getCompraAplicada() != null).ifPresent(n -> {
            throw new ValidacionNegocioException("La nota de crédito de esta compra ya se aplicó en la compra N° "
                    + n.getCompraAplicada().getId() + ": primero desaplicala");
        });
    }

    /** Rearma la nota de la compra con lo marcado como cobrado y no mandado (sin nada marcado, la borra). */
    @Transactional
    public void sincronizar(Compra compra) {
        exigirNoAplicada(compra.getId());
        List<ItemCompra> marcados = compra.getItems().stream().filter(i -> i.getCobradoSinMandar() > 0).toList();
        NotaCreditoProveedor nota = repository.findByCompraId(compra.getId()).orElse(null);
        if (marcados.isEmpty()) {
            if (nota != null) {
                repository.delete(nota);
                repository.flush();
            }
            return;
        }
        if (nota == null) nota = new NotaCreditoProveedor(compra);
        nota.getItems().clear();
        for (ItemCompra ic : marcados) nota.getItems().add(new ItemNotaCreditoProveedor(nota, ic));
        nota.recalcularTotal();
        repository.save(nota);
    }

    @Transactional(readOnly = true)
    public NotaCreditoProveedorResponse deCompra(Long compraId) {
        return repository.findByCompraId(compraId).map(NotaCreditoProveedorResponse::from).orElse(null);
    }

    /** Las del proveedor que todavía se pueden aplicar en esta compra (no las de la propia compra). */
    @Transactional(readOnly = true)
    public List<NotaCreditoProveedorResponse> disponiblesPara(Compra compra) {
        return repository.pendientesDe(compra.getProveedor().getId()).stream()
                .filter(n -> !n.getCompra().getId().equals(compra.getId()))
                .map(NotaCreditoProveedorResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<NotaCreditoProveedorResponse> aplicadasEn(Long compraId) {
        return repository.findByCompraAplicadaIdOrderByFecha(compraId).stream().map(NotaCreditoProveedorResponse::from).toList();
    }

    /** Todas las que falta aplicar (para ver en Compras cuánto nos deben los proveedores). */
    @Transactional(readOnly = true)
    public List<NotaCreditoProveedorResponse> pendientes() {
        return repository.pendientes().stream().map(NotaCreditoProveedorResponse::from).toList();
    }

    @Transactional
    public void aplicar(Long compraId, Long notaId, String emailUsuario) {
        Compra destino = compraRepository.findById(compraId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Compra no encontrada: " + compraId));
        NotaCreditoProveedor nota = obtener(notaId);
        if (!nota.getProveedor().getId().equals(destino.getProveedor().getId())) {
            throw new ValidacionNegocioException("La nota de crédito es de " + nota.getProveedor().getNombre());
        }
        if (nota.getCompra().getId().equals(compraId)) {
            throw new ValidacionNegocioException("La nota de crédito es de esta misma compra: se aplica en una siguiente");
        }
        if (nota.getCompraAplicada() != null) {
            throw new ValidacionNegocioException("Esa nota de crédito ya se aplicó en la compra N° " + nota.getCompraAplicada().getId());
        }
        nota.aplicarEn(destino);
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Nota de crédito de " + nota.getProveedor().getNombre() + " (compra N° " + nota.getCompra().getId()
                        + ") aplicada: −$" + nota.getTotal());
    }

    @Transactional
    public void desaplicar(Long compraId, Long notaId, String emailUsuario) {
        NotaCreditoProveedor nota = obtener(notaId);
        if (nota.getCompraAplicada() == null || !nota.getCompraAplicada().getId().equals(compraId)) {
            throw new ValidacionNegocioException("Esa nota de crédito no está aplicada en esta compra");
        }
        nota.aplicarEn(null);
        auditoriaService.registrar(emailUsuario, "Compra", compraId, AccionAuditoria.ACTUALIZAR,
                "Nota de crédito de la compra N° " + nota.getCompra().getId() + " desaplicada ($" + nota.getTotal() + ")");
    }

    public static BigDecimal total(List<NotaCreditoProveedorResponse> notas) {
        return notas.stream().map(NotaCreditoProveedorResponse::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private NotaCreditoProveedor obtener(Long id) {
        return repository.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Nota de crédito no encontrada: " + id));
    }
}
