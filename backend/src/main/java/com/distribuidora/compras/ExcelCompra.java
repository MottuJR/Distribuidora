package com.distribuidora.compras;

import com.distribuidora.listas.ArchivoLista;
import com.distribuidora.listas.ItemLista;
import com.distribuidora.listas.LectorListaExcel;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Arma el Excel del pedido al proveedor. Si se tiene el Excel original de la lista y trae una
 * columna "PEDIDO", se completa esa columna con los bultos en el mismo archivo (es lo que espera
 * Mariano Max). Si no, se genera un Excel simple con código, descripción y bultos.
 */
@Component
public class ExcelCompra {

    private final LectorListaExcel lector;

    public ExcelCompra(LectorListaExcel lector) {
        this.lector = lector;
    }

    public record Resultado(byte[] contenido, boolean enArchivoOriginal) {
    }

    /** bultosPorCodigo: solo los productos con bultos > 0. */
    public Resultado generar(Optional<ArchivoLista> original, Map<String, Integer> bultosPorCodigo, List<ItemLista> items) {
        if (original.isPresent()) {
            byte[] completado = completarOriginal(original.get().getDatos(), bultosPorCodigo);
            if (completado != null) {
                return new Resultado(completado, true);
            }
        }
        return new Resultado(simple(bultosPorCodigo, items), false);
    }

    /** Null si ninguna hoja tiene columna PEDIDO. */
    private byte[] completarOriginal(byte[] datos, Map<String, Integer> bultosPorCodigo) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(datos));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            boolean algunaHoja = false;
            for (Sheet hoja : wb) {
                Optional<LectorListaExcel.Encabezado> enc = lector.encabezado(hoja);
                if (enc.isEmpty() || enc.get().columnaPedido() < 0 || enc.get().columnaCodigo() < 0) {
                    continue;
                }
                algunaHoja = true;
                LectorListaExcel.Encabezado e = enc.get();
                for (int i = e.fila() + 1; i <= hoja.getLastRowNum(); i++) {
                    Row fila = hoja.getRow(i);
                    if (fila == null) {
                        continue;
                    }
                    Integer bultos = bultosPorCodigo.get(lector.codigoDe(fila.getCell(e.columnaCodigo())));
                    Cell celda = fila.getCell(e.columnaPedido());
                    if (bultos != null) {
                        (celda != null ? celda : fila.createCell(e.columnaPedido())).setCellValue(bultos);
                    } else if (celda != null) {
                        fila.removeCell(celda); // por si el archivo traía algo cargado
                    }
                }
            }
            if (!algunaHoja) {
                return null;
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private byte[] simple(Map<String, Integer> bultosPorCodigo, List<ItemLista> items) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet hoja = wb.createSheet("Pedido");
            String[] titulos = {"Código de Barra", "Descripción", "Presentación", "U. x Bulto", "PEDIDO (bultos)"};
            Row encabezado = hoja.createRow(0);
            for (int c = 0; c < titulos.length; c++) {
                encabezado.createCell(c).setCellValue(titulos[c]);
            }
            int n = 1;
            for (ItemLista item : items) {
                Integer bultos = bultosPorCodigo.get(item.getProducto().getCodigoBarras());
                if (bultos == null) {
                    continue;
                }
                Row r = hoja.createRow(n++);
                r.createCell(0).setCellValue(item.getProducto().getCodigoBarras());
                r.createCell(1).setCellValue(item.getDescripcion());
                r.createCell(2).setCellValue(item.getPresentacion() == null ? "" : item.getPresentacion());
                r.createCell(3).setCellValue(item.getUnidadesPorBulto());
                r.createCell(4).setCellValue(bultos);
            }
            for (int c = 0; c < titulos.length; c++) {
                hoja.autoSizeColumn(c);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Planilla de pedido para proveedores sin Excel original (Baggio): por producto, precio por
     * unidad, bultos y unidades sueltas en columnas separadas, total en unidades y en pesos.
     */
    public byte[] planilla(String proveedor, List<ItemCompra> items) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet hoja = wb.createSheet("Pedido");
            org.apache.poi.ss.usermodel.CellStyle pesos = wb.createCellStyle();
            pesos.setDataFormat(wb.createDataFormat().getFormat("\"$\" #,##0.00"));
            org.apache.poi.ss.usermodel.Font negrita = wb.createFont();
            negrita.setBold(true);
            org.apache.poi.ss.usermodel.CellStyle titulo = wb.createCellStyle();
            titulo.setFont(negrita);

            Row cabecera = hoja.createRow(0);
            cabecera.createCell(0).setCellValue("Pedido a " + proveedor);
            cabecera.getCell(0).setCellStyle(titulo);
            String[] titulos = {"Código", "Descripción", "Precio x unidad", "U. x bulto", "Bultos", "Unidades sueltas",
                    "Total unidades", "Total"};
            Row encabezado = hoja.createRow(2);
            for (int c = 0; c < titulos.length; c++) {
                encabezado.createCell(c).setCellValue(titulos[c]);
                encabezado.getCell(c).setCellStyle(titulo);
            }
            int n = 3;
            long unidades = 0;
            double total = 0;
            List<ItemCompra> ordenados = items.stream().filter(i -> i.unidadesCompradas() > 0)
                    .sorted(java.util.Comparator.comparing(i -> i.getItemLista().getDescripcion())).toList();
            for (ItemCompra i : ordenados) {
                ItemLista item = i.getItemLista();
                double precio = item.getCostoUnitario().doubleValue();
                long cantidad = i.unidadesCompradas();
                Row r = hoja.createRow(n++);
                r.createCell(0).setCellValue(item.getProducto().getCodigoBarras());
                r.createCell(1).setCellValue(item.getDescripcion());
                r.createCell(2).setCellValue(precio);
                r.getCell(2).setCellStyle(pesos);
                r.createCell(3).setCellValue(item.getUnidadesPorBulto());
                r.createCell(4).setCellValue(i.getBultos());
                r.createCell(5).setCellValue(i.getUnidadesSueltas());
                r.createCell(6).setCellValue(cantidad);
                r.createCell(7).setCellValue(Math.round(precio * cantidad * 100) / 100.0);
                r.getCell(7).setCellStyle(pesos);
                unidades += cantidad;
                total += precio * cantidad;
            }
            Row pie = hoja.createRow(n + 1);
            pie.createCell(1).setCellValue("TOTAL");
            pie.getCell(1).setCellStyle(titulo);
            pie.createCell(6).setCellValue(unidades);
            pie.createCell(7).setCellValue(Math.round(total * 100) / 100.0);
            pie.getCell(7).setCellStyle(pesos);
            for (int c = 0; c < titulos.length; c++) {
                hoja.autoSizeColumn(c);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
