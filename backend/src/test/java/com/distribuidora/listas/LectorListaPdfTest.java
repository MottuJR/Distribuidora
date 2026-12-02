package com.distribuidora.listas;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class LectorListaPdfTest {

    @Test
    void leeProductosConSuRubroYSaltaLosRepetidosEntrePaginas() {
        LectorListaPdf.Resultado r = new LectorListaPdf().leerTexto("""
                Lista de Precios
                001  COMESTIBLES
                  001007  LECHES
                    001007001  CHOCOLATADAS BAGGIO
                                  00581  CHOCOLATADA BAGGIO 8 X 1 LT                    16948,398
                Pagina: 1 de 9
                                  00581  CHOCOLATADA BAGGIO 8 X 1 LT                    16948,398
                  001003  SNACKS
                                  01645  FILLS ACANALADA 90 GRS CAJ X 18 UN             1130,8800
                                  00101  BATATA 5 KG CAJON                              10127,433
                """);
        assertThat(r.filas()).hasSize(3);
        assertThat(r.errores()).isEmpty();
        assertThat(r.rubros()).containsExactly("LECHES", "SNACKS");
        assertThat(r.filas().get(0).rubro()).isEqualTo("LECHES");
        LectorListaPdf.Precio choco = r.precios().get("00581");
        assertThat(choco.precioLista()).isEqualByComparingTo("16948.398");
        assertThat(choco.unidadesPorBulto()).isEqualTo(8);
        assertThat(choco.precioPorBulto()).isTrue();
        assertThat(r.precios().get("01645").precioPorBulto()).isFalse();
        assertThat(r.precios().get("00101").unidadesPorBulto()).isEqualTo(1);
    }

    @Test
    void adivinaLasUnidadesPorBultoDeLaDescripcion() {
        assertThat(LectorListaPdf.unidadesPorBulto("FILLS CLASICA 90 GRS CAJ X 18 UN")).isEqualTo(18);
        assertThat(LectorListaPdf.unidadesPorBulto("PURE DE TOMATE LA HUERTA 12  X 530")).isEqualTo(12);
        assertThat(LectorListaPdf.unidadesPorBulto("JABON EN PAN BLANCO SEDILE CAJA X48 UN 200 G")).isEqualTo(48);
        assertThat(LectorListaPdf.unidadesPorBulto("GALLETA TURIMAR CON CHIPS 16 UNID X 400 GRS")).isEqualTo(16);
        assertThat(LectorListaPdf.unidadesPorBulto("ALFAJOR RASTA MINI NEGRO CAJA 6 PACK X 6 UN")).isEqualTo(6);
        assertThat(LectorListaPdf.unidadesPorBulto("YERBA CBSE SILUETA NARANJA DR CORMILLOT 12 X")).isEqualTo(12);
        assertThat(LectorListaPdf.unidadesPorBulto("TURRON DE MANI X 3 KG")).isEqualTo(1);
        assertThat(LectorListaPdf.unidadesPorBulto("ALF. TURIMAR TRIPLE X 24 NEGRO")).isEqualTo(24);
        assertThat(LectorListaPdf.precioPorBulto(new BigDecimal("713"), 48)).isFalse();
    }
}
