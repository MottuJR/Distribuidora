package com.distribuidora.listas;

import com.distribuidora.catalogo.FilaLista;
import com.distribuidora.core.exception.ValidacionNegocioException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lee la lista semanal de un proveedor desde un Excel (.xlsx o .xls).
 *
 * <p>No depende de una posición fija de columnas: busca en las primeras filas la fila de
 * encabezados (la que tiene "código" y "descripción") y ubica cada columna por su título.
 * Si la columna de precio no tiene título (pasa en la lista de ejemplo, donde el precio va
 * después de una columna "$"), toma la última columna con valores numéricos.
 */
@Component
public class LectorListaExcel {

    private static final int FILAS_A_BUSCAR_ENCABEZADO = 30;
    private static final Pattern MILES_CON_PUNTO = Pattern.compile("^\\d{1,3}(\\.\\d{3})+$");

    public record ErrorFila(int numeroFila, String mensaje) {
    }

    public record Resultado(List<FilaLista> filas, List<ErrorFila> errores) {
    }

    private record Columnas(int codigo, int descripcion, int presentacion, int bulto, int precio) {
    }

    private final DataFormatter formatter = new DataFormatter(Locale.ROOT);

    public Resultado leer(InputStream archivo) {
        try (Workbook workbook = WorkbookFactory.create(archivo)) {
            Sheet hoja = workbook.getSheetAt(0);
            int filaEncabezado = buscarFilaEncabezado(hoja);
            Columnas columnas = ubicarColumnas(hoja, filaEncabezado);
            return leerFilas(hoja, filaEncabezado, columnas);
        } catch (IOException | RuntimeException e) {
            if (e instanceof ValidacionNegocioException v) {
                throw v;
            }
            throw new ValidacionNegocioException("No se pudo leer el archivo. ¿Es un Excel (.xlsx o .xls)?");
        }
    }

    private int buscarFilaEncabezado(Sheet hoja) {
        int ultima = Math.min(hoja.getLastRowNum(), FILAS_A_BUSCAR_ENCABEZADO);
        for (int i = hoja.getFirstRowNum(); i <= ultima; i++) {
            Row fila = hoja.getRow(i);
            if (fila == null) {
                continue;
            }
            boolean tieneCodigo = false;
            boolean tieneDescripcion = false;
            for (Cell celda : fila) {
                String texto = normalizar(texto(celda));
                tieneCodigo |= esColumnaCodigo(texto);
                tieneDescripcion |= esColumnaDescripcion(texto);
            }
            if (tieneCodigo && tieneDescripcion) {
                return i;
            }
        }
        throw new ValidacionNegocioException(
                "No se encontró la fila de encabezados (con columnas \"Código\" y \"Descripción\")");
    }

    private Columnas ubicarColumnas(Sheet hoja, int filaEncabezado) {
        int codigo = -1, descripcion = -1, presentacion = -1, bulto = -1, precio = -1;
        for (Cell celda : hoja.getRow(filaEncabezado)) {
            String texto = normalizar(texto(celda));
            int col = celda.getColumnIndex();
            if (texto.isEmpty()) {
                continue;
            }
            if (codigo < 0 && esColumnaCodigo(texto)) {
                codigo = col;
            } else if (descripcion < 0 && esColumnaDescripcion(texto)) {
                descripcion = col;
            } else if (presentacion < 0 && texto.contains("present")) {
                presentacion = col;
            } else if (bulto < 0 && texto.contains("bulto")) {
                bulto = col;
            } else if (precio < 0 && (texto.contains("precio") || texto.contains("costo") || texto.contains("importe"))) {
                precio = col;
            }
        }
        if (bulto < 0) {
            throw new ValidacionNegocioException("No se encontró la columna de unidades por bulto");
        }
        if (precio < 0) {
            precio = ultimaColumnaNumerica(hoja, filaEncabezado, bulto);
        }
        if (precio < 0) {
            throw new ValidacionNegocioException("No se encontró la columna de precio");
        }
        return new Columnas(codigo, descripcion, presentacion, bulto, precio);
    }

    /** La columna más a la derecha (después de la de bulto) con un número en las primeras filas de datos. */
    private int ultimaColumnaNumerica(Sheet hoja, int filaEncabezado, int columnaBulto) {
        int mejor = -1;
        int hasta = Math.min(hoja.getLastRowNum(), filaEncabezado + 10);
        for (int i = filaEncabezado + 1; i <= hasta; i++) {
            Row fila = hoja.getRow(i);
            if (fila == null) {
                continue;
            }
            for (Cell celda : fila) {
                if (celda.getColumnIndex() > columnaBulto && celda.getColumnIndex() > mejor
                        && parsearDecimal(celda) != null) {
                    mejor = celda.getColumnIndex();
                }
            }
        }
        return mejor;
    }

    private Resultado leerFilas(Sheet hoja, int filaEncabezado, Columnas c) {
        List<FilaLista> filas = new ArrayList<>();
        List<ErrorFila> errores = new ArrayList<>();
        Set<String> codigosVistos = new HashSet<>();

        for (int i = filaEncabezado + 1; i <= hoja.getLastRowNum(); i++) {
            Row fila = hoja.getRow(i);
            if (fila == null) {
                continue;
            }
            int numeroFila = i + 1; // como lo ve el usuario en Excel
            String codigo = codigo(fila.getCell(c.codigo()));
            String descripcion = limpiar(texto(fila.getCell(c.descripcion())));
            if (codigo.isEmpty() && descripcion.isEmpty()) {
                continue; // fila vacía o de separación
            }
            if (codigo.isEmpty()) {
                errores.add(new ErrorFila(numeroFila, "Sin código de barras: " + descripcion));
                continue;
            }
            if (descripcion.isEmpty()) {
                errores.add(new ErrorFila(numeroFila, "Sin descripción (código " + codigo + ")"));
                continue;
            }
            BigDecimal bultoDecimal = parsearDecimal(fila.getCell(c.bulto()));
            if (bultoDecimal == null || bultoDecimal.signum() <= 0 || bultoDecimal.stripTrailingZeros().scale() > 0) {
                errores.add(new ErrorFila(numeroFila, "Unidades por bulto inválidas: " + descripcion));
                continue;
            }
            BigDecimal precio = parsearDecimal(fila.getCell(c.precio()));
            if (precio == null || precio.signum() < 0) {
                errores.add(new ErrorFila(numeroFila, "Precio inválido: " + descripcion));
                continue;
            }
            if (!codigosVistos.add(codigo)) {
                errores.add(new ErrorFila(numeroFila, "Código repetido en la lista: " + codigo + " (" + descripcion + ")"));
                continue;
            }
            String presentacion = c.presentacion() < 0 ? "" : limpiar(texto(fila.getCell(c.presentacion())));
            filas.add(new FilaLista(numeroFila, codigo, truncar(descripcion, 200),
                    presentacion.isEmpty() || presentacion.equals("-") ? null : truncar(presentacion, 60),
                    bultoDecimal.intValueExact(), precio.setScale(2, RoundingMode.HALF_UP)));
        }
        if (filas.isEmpty()) {
            throw new ValidacionNegocioException("La lista no tiene ningún producto válido");
        }
        return new Resultado(filas, errores);
    }

    private String codigo(Cell celda) {
        if (celda == null) {
            return "";
        }
        if (celda.getCellType() == CellType.NUMERIC
                || (celda.getCellType() == CellType.FORMULA && celda.getCachedFormulaResultType() == CellType.NUMERIC)) {
            // Un EAN guardado como número: evitar notación científica y el ".0".
            return BigDecimal.valueOf(celda.getNumericCellValue()).setScale(0, RoundingMode.HALF_UP).toPlainString();
        }
        return texto(celda).replaceAll("\\s", "");
    }

    private String texto(Cell celda) {
        return celda == null ? "" : formatter.formatCellValue(celda).trim();
    }

    /** Número desde una celda numérica o desde texto con formato argentino ("$ 3.725,58") o con punto decimal. */
    static BigDecimal parsearDecimal(Cell celda) {
        if (celda == null) {
            return null;
        }
        if (celda.getCellType() == CellType.NUMERIC
                || (celda.getCellType() == CellType.FORMULA && celda.getCachedFormulaResultType() == CellType.NUMERIC)) {
            return BigDecimal.valueOf(celda.getNumericCellValue());
        }
        if (celda.getCellType() != CellType.STRING) {
            return null;
        }
        return parsearDecimal(celda.getStringCellValue());
    }

    static BigDecimal parsearDecimal(String valor) {
        String s = valor.replace("$", "").replaceAll("\\s", "");
        if (s.isEmpty()) {
            return null;
        }
        if (s.contains(",") && s.contains(".")) {
            s = s.lastIndexOf(',') > s.lastIndexOf('.')
                    ? s.replace(".", "").replace(",", ".")   // 3.725,58
                    : s.replace(",", "");                    // 3,725.58
        } else if (s.contains(",")) {
            s = s.replace(",", ".");
        } else if (MILES_CON_PUNTO.matcher(s).matches()) {
            s = s.replace(".", "");                          // 21.389 (miles)
        }
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean esColumnaCodigo(String texto) {
        return texto.contains("codigo") || texto.equals("cod") || texto.startsWith("cod.") || texto.contains("ean");
    }

    private static boolean esColumnaDescripcion(String texto) {
        return texto.contains("descrip") || texto.equals("producto") || texto.equals("articulo");
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    private static String limpiar(String texto) {
        return texto.replaceAll("\\s+", " ").trim();
    }

    private static String truncar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max);
    }
}
