package com.distribuidora.compras;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Arma un PDF simple con una línea de texto por renglón, como el remito del mayorista. */
public final class RemitoDePrueba {

    private RemitoDePrueba() {
    }

    public static byte[] pdf(String... lineas) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            PDPage pagina = new PDPage();
            doc.addPage(pagina);
            try (PDPageContentStream contenido = new PDPageContentStream(doc, pagina)) {
                contenido.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 9);
                float y = 750;
                for (String linea : lineas) {
                    contenido.beginText();
                    contenido.newLineAtOffset(30, y);
                    contenido.showText(linea);
                    contenido.endText();
                    y -= 14;
                }
            }
            doc.save(salida);
            return salida.toByteArray();
        }
    }
}
