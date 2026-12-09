package com.distribuidora.catalogo;

import com.distribuidora.proveedores.Proveedor;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PrecioServiceTest {

    private final PrecioService precioService = new PrecioService();
    private static final BigDecimal GENERAL = new BigDecimal("30");

    private Producto producto(BigDecimal margenProducto, BigDecimal margenCategoria) {
        Producto p = new Producto(new Proveedor("X"), "1", "ACEITE", "900 cc", 12, new BigDecimal("3019.8146"));
        p.setMargenPorcentaje(margenProducto);
        if (margenCategoria != null || margenProducto == null) {
            Categoria c = new Categoria("Aceites");
            c.setMargenPorcentaje(margenCategoria);
            p.setCategoria(c);
        }
        return p;
    }

    @Test
    void sinMargenPropioNiDeCategoriaUsaElGeneral() {
        PrecioVenta precio = precioService.calcular(producto(null, null), new BigDecimal("3019.8146"), 12, GENERAL);

        assertThat(precio.origenMargen()).isEqualTo(OrigenMargen.GENERAL);
        assertThat(precio.margenPorcentaje()).isEqualByComparingTo("30");
        assertThat(precio.precioUnitario()).isEqualByComparingTo("3925.76"); // 3019.8146 * 1.30 = 3925.75898
        assertThat(precio.precioBulto()).isEqualByComparingTo("47109.12"); // unitario redondeado * 12
    }

    @Test
    void laCategoriaPisaAlGeneralYElProductoALaCategoria() {
        assertThat(precioService.calcular(producto(null, new BigDecimal("20")), new BigDecimal("100"), 6, GENERAL))
                .satisfies(p -> {
                    assertThat(p.origenMargen()).isEqualTo(OrigenMargen.CATEGORIA);
                    assertThat(p.precioUnitario()).isEqualByComparingTo("120.00");
                });
        assertThat(precioService.calcular(producto(new BigDecimal("12.5"), new BigDecimal("20")), new BigDecimal("100"), 6, GENERAL))
                .satisfies(p -> {
                    assertThat(p.origenMargen()).isEqualTo(OrigenMargen.PRODUCTO);
                    assertThat(p.precioUnitario()).isEqualByComparingTo("112.50");
                    assertThat(p.precioBulto()).isEqualByComparingTo("675.00");
                });
    }

    @Test
    void elMargenDelProveedorPisaAlGeneralPeroNoALaCategoria() {
        Producto conProveedor = producto(null, null);
        conProveedor.getProveedor().setMargenPorcentaje(new BigDecimal("25"));
        assertThat(precioService.calcular(conProveedor, new BigDecimal("100"), 6, GENERAL)).satisfies(p -> {
            assertThat(p.origenMargen()).isEqualTo(OrigenMargen.PROVEEDOR);
            assertThat(p.precioUnitario()).isEqualByComparingTo("125.00");
        });

        Producto conCategoria = producto(null, new BigDecimal("20"));
        conCategoria.getProveedor().setMargenPorcentaje(new BigDecimal("25"));
        assertThat(precioService.calcular(conCategoria, new BigDecimal("100"), 6, GENERAL).origenMargen())
                .isEqualTo(OrigenMargen.CATEGORIA);
    }

    @Test
    void margenCeroDejaElPrecioIgualAlCosto() {
        PrecioVenta precio = precioService.calcular(producto(BigDecimal.ZERO, null), new BigDecimal("986.7649"), 18, GENERAL);
        assertThat(precio.precioUnitario()).isEqualByComparingTo("986.76");
    }
}
