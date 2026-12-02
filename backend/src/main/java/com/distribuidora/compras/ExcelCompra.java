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
}
