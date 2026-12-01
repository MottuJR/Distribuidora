package com.distribuidora.listas;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Arma en memoria un .xlsx con el mismo formato que la lista de ejemplo del mayorista. */
final class ExcelDePrueba {

    private ExcelDePrueba() {
    }

    /** Cada fila: código, descripción, presentación, unidades por bulto, precio (Object: número o texto). */
    static byte[] lista(Object[]... filas) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet hoja = wb.createSheet("Lista");
            hoja.createRow(0).createCell(0).setCellValue("LISTA ALMACEN");
            Row encabezado = hoja.createRow(2);
            encabezado.createCell(0).setCellValue("Código de Barra");
            encabezado.createCell(1).setCellValue("Descripción");
            encabezado.createCell(2).setCellValue("Presentación");
            encabezado.createCell(3).setCellValue("U. x Bulto");
            // columnas 4 ("$") y 5 (precio) sin título, como en la lista real
            int i = 3;
            for (Object[] f : filas) {
                Row r = hoja.createRow(i++);
                poner(r, 0, f[0]);
                poner(r, 1, f[1]);
                poner(r, 2, f[2]);
                poner(r, 3, f[3]);
                r.createCell(4).setCellValue("$");
                poner(r, 5, f[4]);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static void poner(Row r, int col, Object valor) {
        if (valor == null) {
            return;
        }
        if (valor instanceof Number n) {
            r.createCell(col).setCellValue(n.doubleValue());
        } else {
            r.createCell(col).setCellValue(valor.toString());
        }
    }
}
