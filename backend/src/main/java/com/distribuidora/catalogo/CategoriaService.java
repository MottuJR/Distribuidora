package com.distribuidora.catalogo;

import com.distribuidora.catalogo.dto.CategoriaRequest;
import com.distribuidora.catalogo.dto.CategoriaResponse;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoriaService {

    private final CategoriaRepository categoriaRepository;
    private final AuditoriaService auditoriaService;

    public CategoriaService(CategoriaRepository categoriaRepository, AuditoriaService auditoriaService) {
        this.categoriaRepository = categoriaRepository;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public List<CategoriaResponse> listar() {
        return categoriaRepository.findAllByOrderByNombreAsc().stream().map(CategoriaResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Categoria obtener(Long id) {
        return categoriaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría no encontrada: " + id));
    }

    @Transactional
    public CategoriaResponse crear(CategoriaRequest request, String emailUsuario) {
        String nombre = request.nombre().trim();
        if (categoriaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictoException("Ya existe una categoría con ese nombre");
        }
        Categoria categoria = new Categoria(nombre);
        categoria.setMargenPorcentaje(request.margenPorcentaje());
        categoria = categoriaRepository.save(categoria);
        auditoriaService.registrar(emailUsuario, "Categoria", categoria.getId(), AccionAuditoria.CREAR, "Alta de " + nombre);
        return CategoriaResponse.from(categoria);
    }

    @Transactional
    public CategoriaResponse actualizar(Long id, CategoriaRequest request, String emailUsuario) {
        Categoria categoria = obtener(id);
        String nombre = request.nombre().trim();
        if (categoriaRepository.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw new ConflictoException("Ya existe una categoría con ese nombre");
        }
        String detalle = "Edición de " + nombre;
        if (!java.util.Objects.equals(categoria.getMargenPorcentaje(), request.margenPorcentaje())) {
            detalle += " (margen " + categoria.getMargenPorcentaje() + " → " + request.margenPorcentaje() + ")";
        }
        categoria.setNombre(nombre);
        categoria.setMargenPorcentaje(request.margenPorcentaje());
        if (request.activo() != null) {
            categoria.setActivo(request.activo());
        }
        auditoriaService.registrar(emailUsuario, "Categoria", id, AccionAuditoria.ACTUALIZAR, detalle);
        return CategoriaResponse.from(categoria);
    }
}
