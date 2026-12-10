package com.distribuidora.core.auditoria;

import com.distribuidora.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class AuditoriaIT extends AbstractIntegrationTest {

    @Autowired
    private AuditoriaService auditoriaService;

    /** Un pedido con muchos descuentos deja un detalle largo: antes pasaba de 500 caracteres y no se guardaba. */
    @Test
    void elDetalleLargoSeGuardaEntero() {
        String detalle = "Precio especial: " + "PRODUCTO DE PRUEBA 12X500 a $1234.56 con 10% de descuento; ".repeat(60);
        auditoriaService.registrar("nadie@ejemplo.com", "Pedido", 999_999L, AccionAuditoria.ACTUALIZAR, detalle);

        assertThat(auditoriaService.listar("Pedido", 999_999L))
                .anySatisfy(r -> assertThat(r.detalle()).isEqualTo(detalle));
    }
}
