package com.distribuidora.listas;

import com.distribuidora.catalogo.FilaLista;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.listas.LectorListaExcel.ErrorFila;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lee la lista de precios en PDF de Baggio ("Lista de Precios", por familias).
 *
 * <p>Cada producto es una línea {@code código(5) descripción precio}. No trae código de barras (se
 * usa el código interno), ni unidades por bulto, y el precio a veces es por unidad y a veces por
 * caja. Las unidades por bulto se adivinan de la descripción ("12 X 500", "CAJA X 18 UN") y si el
 * precio es por caja, por el monto; las dos cosas las confirma el dueño la primera vez.
 */
@Component
public class LectorListaPdf {

    private static final Pattern PRODUCTO = Pattern.compile("^\\s*(\\d{4,6})\\s+(.+?)\\s+(\\d[\\d.]*,\\d+)\\s*$");
    /** Familias: 001 COMESTIBLES, 001003 SNACKS, 001003001 SNACKS FILLS. */
    private static final Pattern FAMILIA = Pattern.compile("^\\s*(\\d{3}|\\d{6}|\\d{9})\\s+(\\D.*?)\\s*$");

    private static final String MEDIDA = "(?:KG|KGS|K|GR|GRS|G|LT|LTS|L|LITROS?|CC|C\\.C|ML|MTS|M|MM|CM)\\b";
    private static final Pattern X_UNIDADES = Pattern.compile("X\\s*(\\d{1,3})\\s*(?:UN|UNI|UNID|UNIDADES|U|SOB|SOBRES|PACK)\\b");
    private static final Pattern UNIDADES_X = Pattern.compile("\\b(\\d{1,3})\\s*(?:UN|UNID|UNIDADES|DISP)\\b");
    /** Descripción cortada: "... 12 X" al final. */
    private static final Pattern N_X_FIN = Pattern.compile("\\b(\\d{1,3})\\s*[X*]\\s*$");
    private static final Pattern N_X_MEDIDA = Pattern.compile("\\b(\\d{1,3})\\s*[X*]\\s*\\d");
    private static final Pattern X_N = Pattern.compile("\\bX\\s*(\\d{1,3})\\b(?!\\s*[,.]?\\d*\\s*" + MEDIDA + ")");

    /** Cómo vino un producto en el PDF y lo que se adivinó. */
    public record Precio(BigDecimal precioLista, int unidadesPorBulto, boolean precioPorBulto) {
    }

    /** filas: con el precio tal como vino (todavía no es costo por unidad). */
    public record Resultado(List<FilaLista> filas, Map<String, Precio> precios, List<ErrorFila> errores, List<String> rubros) {
    }

    public static boolean esPdf(byte[] archivo) {
        return archivo.length > 4 && archivo[0] == '%' && archivo[1] == 'P' && archivo[2] == 'D' && archivo[3] == 'F';
    }

    public Resultado leer(byte[] pdf) {
        String texto;
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            texto = stripper.getText(doc);
        } catch (IOException e) {
            throw new ValidacionNegocioException("No se pudo leer el PDF de la lista");
        }
        return leerTexto(texto);
    }

    Resultado leerTexto(String texto) {
        List<FilaLista> filas = new ArrayList<>();
        Map<String, Precio> precios = new HashMap<>();
        List<ErrorFila> errores = new ArrayList<>();
        Set<String> rubros = new LinkedHashSet<>();
        String rubro = null;
        int numero = 0;
        for (String linea : texto.split("\\R")) {
            numero++;
            Matcher p = PRODUCTO.matcher(linea);
            if (p.matches()) {
                String codigo = p.group(1);
                String descripcion = p.group(2).replaceAll("\\s{2,}", " ").strip();
                BigDecimal precio = numero(p.group(3));
                Precio anterior = precios.get(codigo);
                if (anterior != null && anterior.precioLista().compareTo(precio) == 0) continue; // repetido al cambiar de página
                if (anterior != null) {
                    errores.add(new ErrorFila(rubro, numero, "Código " + codigo + " repetido: se toma el primero"));
                    continue;
                }
                if (precio.signum() <= 0) {
                    errores.add(new ErrorFila(rubro, numero, descripcion + ": sin precio"));
                    continue;
                }
                int porBulto = unidadesPorBulto(descripcion);
                precios.put(codigo, new Precio(precio, porBulto, precioPorBulto(precio, porBulto)));
                filas.add(new FilaLista(rubro, numero, codigo, descripcion, null, porBulto, precio));
                continue;
            }
            Matcher f = FAMILIA.matcher(linea);
            if (f.matches() && f.group(1).length() == 6) {
                rubro = recortar(f.group(2).replaceAll("\\s{2,}", " "));
                rubros.add(rubro);
            }
        }
        if (filas.isEmpty()) {
            throw new ValidacionNegocioException("El PDF no parece una lista de precios: no se encontraron productos");
        }
        return new Resultado(filas, precios, errores, List.copyOf(rubros));
    }

    /** Cuántas unidades trae la caja, según la descripción; 1 si no lo dice. */
    static int unidadesPorBulto(String descripcion) {
        String d = descripcion.toUpperCase();
        for (Pattern patron : List.of(N_X_MEDIDA, X_UNIDADES, UNIDADES_X, N_X_FIN, X_N)) {
            Matcher m = patron.matcher(d);
            if (m.find()) {
                int n = Integer.parseInt(m.group(1));
                if (n > 1 && n <= 500) return n;
            }
        }
        return 1;
    }

    /**
     * Adivina si el precio es por caja: los precios por caja son altos (más de $2.200) y divididos
     * por las unidades siguen siendo razonables. Es solo una sugerencia: lo confirma el dueño.
     */
    static boolean precioPorBulto(BigDecimal precio, int unidadesPorBulto) {
        if (unidadesPorBulto <= 1) return false;
        BigDecimal porUnidad = precio.divide(BigDecimal.valueOf(unidadesPorBulto), 2, java.math.RoundingMode.HALF_UP);
        return precio.compareTo(BigDecimal.valueOf(2200)) >= 0 && porUnidad.compareTo(BigDecimal.valueOf(150)) >= 0;
    }

    /** "10127,433" o "1.130,88" → número. */
    static BigDecimal numero(String texto) {
        return new BigDecimal(texto.replace(".", "").replace(',', '.'));
    }

    private static String recortar(String s) {
        return s.length() > 60 ? s.substring(0, 60) : s;
    }
}
