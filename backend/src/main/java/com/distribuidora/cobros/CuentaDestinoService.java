package com.distribuidora.cobros;

import com.distribuidora.socios.SocioRepository;
import com.distribuidora.cobros.dto.CuentaDestinoDto;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CuentaDestinoService {

    private final CuentaDestinoRepository repository;
    private final AuditoriaService auditoriaService;
    private final SocioRepository socioRepository;

    public CuentaDestinoService(CuentaDestinoRepository repository, AuditoriaService auditoriaService,
                                SocioRepository socioRepository) {
        this.repository = repository;
        this.auditoriaService = auditoriaService;
        this.socioRepository = socioRepository;
    }

    @Transactional(readOnly = true)
    public List<CuentaDestinoDto> listar() {
        return repository.findAllByOrderByNombreAsc().stream().map(CuentaDestinoDto::from).toList();
    }

    @Transactional(readOnly = true)
    public CuentaDestino obtener(Long id) {
        return repository.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Cuenta no encontrada: " + id));
    }

    @Transactional
    public CuentaDestinoDto crear(CuentaDestinoDto dto, String emailUsuario) {
        String nombre = dto.nombre().trim();
        if (repository.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictoException("Ya existe una cuenta con ese nombre");
        }
        CuentaDestino cuenta = new CuentaDestino(nombre);
        aplicar(cuenta, dto);
        cuenta = repository.save(cuenta);
        auditoriaService.registrar(emailUsuario, "CuentaDestino", cuenta.getId(), AccionAuditoria.CREAR, "Alta de " + nombre);
        return CuentaDestinoDto.from(cuenta);
    }

    @Transactional
    public CuentaDestinoDto actualizar(Long id, CuentaDestinoDto dto, String emailUsuario) {
        CuentaDestino cuenta = obtener(id);
        String nombre = dto.nombre().trim();
        if (repository.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw new ConflictoException("Ya existe una cuenta con ese nombre");
        }
        cuenta.setNombre(nombre);
        aplicar(cuenta, dto);
        if (dto.activa() != null) {
            cuenta.setActiva(dto.activa());
        }
        auditoriaService.registrar(emailUsuario, "CuentaDestino", id, AccionAuditoria.ACTUALIZAR, "Edición de " + nombre);
        return CuentaDestinoDto.from(cuenta);
    }

    private void aplicar(CuentaDestino c, CuentaDestinoDto dto) {
        if (dto.socioId() != null && !socioRepository.existsById(dto.socioId())) {
            throw new RecursoNoEncontradoException("Socio no encontrado: " + dto.socioId());
        }
        c.setSocioId(dto.socioId());
        c.setTitular(dto.titular() == null || dto.titular().isBlank() ? null : dto.titular().trim());
        c.setAliasCbu(dto.aliasCbu() == null || dto.aliasCbu().isBlank() ? null : dto.aliasCbu().trim());
    }
}
