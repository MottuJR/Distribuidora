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
     * Planilla de pedido para el proveedor (cuando no hay un Excel suyo para completar), con el mismo formato
     * que la lista de Mariano Max: encabezado violeta, Arial 10 centrado con bordes finos, orden alfabético,
     * primera fila fija y al pie "B&B Distribuidora - fecha" y el número de página.
     */
    public byte[] planilla(String proveedor, List<ItemCompra> items) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            org.apache.poi.xssf.usermodel.XSSFSheet hoja = wb.createSheet("Pedido");
            List<ItemCompra> ordenados = items.stream().filter(i -> i.unidadesCompradas() > 0)
                    .sorted(java.util.Comparator.comparing(i -> i.getItemLista().getDescripcion())).toList();
            boolean conSueltas = ordenados.stream().anyMatch(i -> i.getUnidadesSueltas() > 0);

            List<String> titulos = new java.util.ArrayList<>(List.of("Descripción", "Presentación", "U. x Bulto", "PRECIO",
                    "Código de Barra", "PEDIDO"));
            if (conSueltas) titulos.add("UNIDADES");
            int[] anchos = {55, 14, 11, 14, 18, 10, 11};
            for (int c = 0; c < titulos.size(); c++) hoja.setColumnWidth(c, anchos[c] * 256);

            var cabecera = estilo(wb, true);
            var texto = estilo(wb, false);
            var entero = estilo(wb, false);
            entero.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
            var precio = estilo(wb, false);
            precio.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            var pedido = estilo(wb, false);
            pedido.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
            pedido.getFont().setBold(true);

            Row cab = hoja.createRow(0);
            for (int c = 0; c < titulos.size(); c++) celda(cab, c, titulos.get(c), cabecera);
            int n = 1;
            for (ItemCompra i : ordenados) {
                ItemLista item = i.getItemLista();
                Row r = hoja.createRow(n++);
                celda(r, 0, item.getDescripcion(), texto);
                celda(r, 1, item.getPresentacion() != null ? item.getPresentacion() : "", texto);
                numero(r, 2, item.getUnidadesPorBulto(), entero);
                numero(r, 3, item.getCostoUnitario().doubleValue(), precio);
                celda(r, 4, item.getProducto().getCodigoBarras().startsWith("MAN-") ? "" : item.getProducto().getCodigoBarras(), texto);
                numero(r, 5, i.getBultos(), pedido);
                if (conSueltas) numero(r, 6, i.getUnidadesSueltas(), pedido);
            }

            hoja.createFreezePane(0, 1);
            hoja.setRepeatingRows(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, titulos.size() - 1));
            hoja.getPrintSetup().setPaperSize(org.apache.poi.ss.usermodel.PrintSetup.A4_PAPERSIZE);
            hoja.setFitToPage(true);
            hoja.getPrintSetup().setFitWidth((short) 1);
            hoja.getPrintSetup().setFitHeight((short) 0);
            String fecha = java.time.LocalDateTime.now(java.time.ZoneId.of("America/Argentina/Buenos_Aires"))
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
            hoja.getFooter().setCenter("B&&B Distribuidora - " + fecha);
            hoja.getFooter().setRight("Página &P de &N");
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Arial 10 centrado con bordes finos; la cabecera en violeta con letra blanca (como la lista de Mariano Max). */
    private static org.apache.poi.xssf.usermodel.XSSFCellStyle estilo(XSSFWorkbook wb, boolean cabecera) {
        var fuente = wb.createFont();
        fuente.setFontName("Arial");
        fuente.setFontHeightInPoints((short) 10);
        var s = wb.createCellStyle();
        s.setFont(fuente);
        s.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
        s.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);
        s.setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        s.setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        s.setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        s.setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        if (cabecera) {
            fuente.setColor(org.apache.poi.ss.usermodel.IndexedColors.WHITE.getIndex());
            s.setFillForegroundColor(new org.apache.poi.xssf.usermodel.XSSFColor(new byte[]{(byte) 0x80, 0x00, (byte) 0x80}, null));
            s.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);
        }
        return s;
    }

    private static void celda(Row r, int c, String valor, org.apache.poi.ss.usermodel.CellStyle estilo) {
        Cell cell = r.createCell(c);
        cell.setCellValue(valor);
        cell.setCellStyle(estilo);
    }

    private static void numero(Row r, int c, double valor, org.apache.poi.ss.usermodel.CellStyle estilo) {
        Cell cell = r.createCell(c);
        cell.setCellValue(valor);
        cell.setCellStyle(estilo);
    }
}
