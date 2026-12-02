package com.distribuidora.compras;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RemitoPdfTest {

    private final RemitoPdf lector = new RemitoPdf();

    @Test
    void leeRenglonesConVariosCodigosYDescripcionCortada() {
        RemitoPdf.Remito r = lector.leerTexto("""
                Presupuesto Nº 30.248
                Fecha: 01/12/2026
                0007790070 - FIDEOS TALLARIN 500 GR 20,00 3 1.234,50 74.070,00
                17790070 - (BULTO) CAJA
                0007790080 - YERBA 1 KG 10,00 1 2.000,00 20.000,00
                7790081 - SUAVE
                Importe total: 94.070,00
                """);
        assertThat(r.numero()).isEqualTo("30.248");
        assertThat(r.fecha()).isEqualTo("01/12/2026");
        assertThat(r.importeTotal()).isEqualByComparingTo("94070");
        assertThat(r.renglones()).hasSize(2);
        RemitoPdf.Renglon fideos = r.renglones().get(0);
        assertThat(fideos.codigos()).containsExactly("7790070", "17790070");
        assertThat(fideos.descripcion()).isEqualTo("FIDEOS TALLARIN 500 GR (BULTO) CAJA");
        assertThat(fideos.unidadesPorBulto()).isEqualTo(20);
        assertThat(fideos.bultos()).isEqualTo(3);
        assertThat(fideos.precioUnitario()).isEqualByComparingTo("1234.50");
        assertThat(r.renglones().get(1).descripcion()).isEqualTo("YERBA 1 KG SUAVE");
    }

    @Test
    void unPdfSinRenglonesNoEsUnRemito() {
        assertThatThrownBy(() -> lector.leerTexto("Hola\nnada que ver")).hasMessageContaining("no parece un remito");
    }
}
