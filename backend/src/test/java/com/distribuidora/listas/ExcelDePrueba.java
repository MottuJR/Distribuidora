package com.distribuidora.listas;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Arma en memoria un .xlsx con el mismo formato que la lista de ejemplo del mayorista. */
public final class ExcelDePrueba {

    private ExcelDePrueba() {
    }

    /** Cada fila: código, descripción, presentación, unidades por bulto, precio (Object: número o texto). */
    public static byte[] lista(Object[]... filas) throws IOException {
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

    /**
     * Formato real del mayorista: varias hojas (una por rubro), el código de barras casi al final,
     * precio con 4 decimales, "Stock CD" Si/No y columnas de pallets y PEDIDO que se ignoran.
     * Cada fila: código, descripción, presentación, unidades por bulto, precio, stock ("Si"/"No").
     */
    public static byte[] formatoMayorista(java.util.Map<String, Object[][]> hojas) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (var entrada : hojas.entrySet()) {
                Sheet hoja = wb.createSheet(entrada.getKey());
                String[] titulos = {"Descripción                    ", "Presentación", "U. x Bulto", "PRECIO ",
                        "Bultos x Pallet", "Bultos x Base Pallet", "Stock CD", "Código de Barra", "PEDIDO"};
                Row encabezado = hoja.createRow(0);
                for (int c = 0; c < titulos.length; c++) {
                    encabezado.createCell(c).setCellValue(titulos[c]);
                }
                int i = 1;
                for (Object[] f : entrada.getValue()) {
                    Row r = hoja.createRow(i++);
                    poner(r, 0, f[1]);
                    poner(r, 1, f[2]);
                    poner(r, 2, f[3]);
                    poner(r, 3, f[4]);
                    poner(r, 4, 60);
                    poner(r, 5, 12);
                    poner(r, 6, f[5]);
                    poner(r, 7, f[0]);
                }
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
