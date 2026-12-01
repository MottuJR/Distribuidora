package com.distribuidora.listas;

import com.distribuidora.catalogo.FilaLista;
import com.distribuidora.core.exception.ValidacionNegocioException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LectorListaExcelTest {

    private final LectorListaExcel lector = new LectorListaExcel();

    @Test
    void leeFilasConPrecioSinTituloYCodigoNumerico() throws Exception {
        byte[] excel = ExcelDePrueba.lista(
                new Object[]{7792180001641d, "ACEITE CAÑUELAS GIRASOL", "900 CC.", 12, 3725.58},
                new Object[]{"77903785", "ALFAJOR MILKA TRIPLE MOUSSE", "55gr.", "36", "1.364,84"});

        LectorListaExcel.Resultado r = lector.leer(new ByteArrayInputStream(excel));

        assertThat(r.errores()).isEmpty();
        assertThat(r.filas()).hasSize(2);
        FilaLista aceite = r.filas().get(0);
        assertThat(aceite.codigoBarras()).isEqualTo("7792180001641");
        assertThat(aceite.descripcion()).isEqualTo("ACEITE CAÑUELAS GIRASOL");
        assertThat(aceite.unidadesPorBulto()).isEqualTo(12);
        assertThat(aceite.costoUnitario()).isEqualByComparingTo("3725.58");
        assertThat(aceite.numeroFila()).isEqualTo(4);
        assertThat(r.filas().get(1).costoUnitario()).isEqualByComparingTo("1364.84");
    }

    @Test
    void reportaErroresSinFrenarLaImportacion() throws Exception {
        byte[] excel = ExcelDePrueba.lista(
                new Object[]{"111", "BIEN", "-", 6, 100},
                new Object[]{null, "SIN CODIGO", "1 kg", 6, 100},
                new Object[]{"222", "BULTO MALO", "1 kg", 0, 100},
                new Object[]{"333", "SIN PRECIO", "1 kg", 6, null},
                new Object[]{"111", "REPETIDO", "1 kg", 6, 100},
                new Object[]{null, null, null, null, null});

        LectorListaExcel.Resultado r = lector.leer(new ByteArrayInputStream(excel));

        assertThat(r.filas()).extracting(FilaLista::codigoBarras).containsExactly("111");
        assertThat(r.filas().get(0).presentacion()).isNull(); // "-" se toma como vacío
        assertThat(r.errores()).hasSize(4);
    }

    @Test
    void rechazaArchivoQueNoEsExcel() {
        assertThatThrownBy(() -> lector.leer(new ByteArrayInputStream("hola".getBytes())))
                .isInstanceOf(ValidacionNegocioException.class);
    }

    @Test
    void parseaNumerosEnFormatoArgentinoYConPunto() {
        assertThat(LectorListaExcel.parsearDecimal("$ 21.389,28")).isEqualByComparingTo("21389.28");
        assertThat(LectorListaExcel.parsearDecimal("986,76")).isEqualByComparingTo("986.76");
        assertThat(LectorListaExcel.parsearDecimal("3725.58")).isEqualByComparingTo("3725.58");
        assertThat(LectorListaExcel.parsearDecimal("21.389")).isEqualByComparingTo(new BigDecimal("21389"));
        assertThat(LectorListaExcel.parsearDecimal("3,725.58")).isEqualByComparingTo("3725.58");
        assertThat(LectorListaExcel.parsearDecimal("$")).isNull();
    }
}
