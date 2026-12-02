package com.distribuidora.configuracion;

import com.distribuidora.configuracion.dto.ConfiguracionDto;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class ConfiguracionService {

    private final ConfiguracionRepository repository;
    private final AuditoriaService auditoriaService;

    public ConfiguracionService(ConfiguracionRepository repository, AuditoriaService auditoriaService) {
        this.repository = repository;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public BigDecimal margenGeneral() {
        return obtener().getMargenGeneral();
    }

    @Transactional(readOnly = true)
    public ConfiguracionDto consultar() {
        return new ConfiguracionDto(obtener().getMargenGeneral());
    }

    @Transactional
    public ConfiguracionDto actualizar(ConfiguracionDto dto, String emailUsuario) {
        Configuracion configuracion = obtener();
        BigDecimal anterior = configuracion.getMargenGeneral();
        configuracion.setMargenGeneral(dto.margenGeneral());
        if (anterior.compareTo(dto.margenGeneral()) != 0) {
            auditoriaService.registrar(emailUsuario, "Configuracion", (long) Configuracion.ID, AccionAuditoria.ACTUALIZAR,
                    "Margen general " + anterior + "% → " + dto.margenGeneral() + "%");
        }
        return new ConfiguracionDto(configuracion.getMargenGeneral());
    }

    private Configuracion obtener() {
        return repository.findById(Configuracion.ID)
                .orElseThrow(() -> new IllegalStateException("Falta la fila de configuración (migración V6)"));
    }
}
