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
    void lasUnidadesPorBultoCortadasEnDosLineasNoPeganElRenglonAlAnterior() {
        // "216,00" no entra en la celda: queda "216,0" y abajo "0" (jugo Arcor, remito del 09/12/2026).
        RemitoPdf.Remito r = lector.leerTexto("""
                Presupuesto Nº 30.311
                7792410517348 - GRANADINA CUSENIER 750 CC. 12,00 1 4.152,30 49.827,60
                7792410128803 -
                7790580142766 - JUGO ARCOR DURAZNO 15 GR. 216,0 1 208,47 45.029,52
                17790580144392- 0
                7790580143244 - JUGO ARCOR FRUTILLA 15 GR. 216,0 2 208,47 90.059,04
                17790580144385- 0
                """);

        assertThat(r.renglones()).hasSize(3);
        assertThat(r.renglones().get(0).codigos()).containsExactly("7792410517348", "7792410128803");
        RemitoPdf.Renglon jugo = r.renglones().get(2);
        assertThat(jugo.codigos()).containsExactly("7790580143244", "17790580144385");
        assertThat(jugo.descripcion()).isEqualTo("JUGO ARCOR FRUTILLA 15 GR.");
        assertThat(jugo.unidadesPorBulto()).isEqualTo(216);
        assertThat(jugo.bultos()).isEqualTo(2);
    }

    @Test
    void unPdfSinRenglonesNoEsUnRemito() {
        assertThatThrownBy(() -> lector.leerTexto("Hola\nnada que ver")).hasMessageContaining("no parece un remito");
    }
}
