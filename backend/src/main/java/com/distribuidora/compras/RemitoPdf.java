package com.distribuidora.compras;

import com.distribuidora.core.exception.ValidacionNegocioException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lee el remito en PDF que entrega el mayorista (formato Mariano Max: "Presupuesto Nº ...").
 *
 * <p>Cada renglón es una línea que empieza con un código de barras y termina con
 * {@code unidades x bulto, bultos, precio unitario, monto}. Debajo pueden venir más códigos del
 * mismo producto (el del bulto, otros) y la continuación de la descripción; también al principio
 * de la página siguiente si el renglón quedó cortado. Si las unidades por bulto no entran en la celda
 * ("216,00" en el jugo Arcor) se cortan en dos líneas ("216,0" y abajo "0"): por eso los decimales son opcionales.
 */
@Component
public class RemitoPdf {

    private static final Pattern RENGLON = Pattern.compile(
            "^(\\d{6,20})\\s*-\\s*(.*?)\\s+(\\d+(?:,\\d{1,2})?)\\s+(\\d+)\\s+([\\d.]+,\\d{2})\\s+([\\d.]+,\\d{2})\\s*$");
    private static final Pattern CODIGO = Pattern.compile("^(\\d{6,20})\\s*-\\s*(.*)$");
    private static final Pattern NUMERO = Pattern.compile("N\\S*\\s*([\\d.]+)");
    private static final Pattern FECHA = Pattern.compile("Fecha:\\s*(\\d{2}/\\d{2}/\\d{4})");
    private static final Pattern TOTAL = Pattern.compile("Importe total:\\s*([\\d.]+,\\d{2})");

    /** codigos: todos los que trae el renglón (unidad, bulto...), sin ceros adelante. */
    public record Renglon(List<String> codigos, String descripcion, int unidadesPorBulto, int bultos,
                          BigDecimal precioUnitario, BigDecimal monto) {
    }

    public record Remito(String numero, String fecha, BigDecimal importeTotal, List<Renglon> renglones) {
    }

    public Remito leer(byte[] pdf) {
        String texto;
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            texto = stripper.getText(doc);
        } catch (IOException e) {
            throw new ValidacionNegocioException("No se pudo leer el PDF del remito");
        }
        return leerTexto(texto);
    }

    Remito leerTexto(String texto) {
        String numero = null, fecha = null;
        BigDecimal total = null;
        List<Renglon> renglones = new ArrayList<>();
        Set<String> codigos = null;
        StringBuilder descripcion = null;
        String[] cabecera = null;

        for (String crudo : texto.split("\\R")) {
            String linea = crudo.strip();
            if (linea.isEmpty()) continue;
            if (numero == null && linea.startsWith("Presupuesto")) {
                Matcher m = NUMERO.matcher(linea);
                if (m.find()) numero = m.group(1);
            }
            Matcher mf = FECHA.matcher(linea);
            if (fecha == null && mf.find()) fecha = mf.group(1);
            Matcher mt = TOTAL.matcher(linea);
            if (total == null && mt.find()) total = numero(mt.group(1));

            Matcher r = RENGLON.matcher(linea);
            if (r.matches()) {
                if (codigos != null) renglones.add(renglon(codigos, descripcion, cabecera));
                codigos = new LinkedHashSet<>();
                codigos.add(sinCeros(r.group(1)));
                descripcion = new StringBuilder(r.group(2));
                cabecera = new String[]{r.group(3), r.group(4), r.group(5), r.group(6)};
                continue;
            }
            Matcher c = CODIGO.matcher(linea);
            if (c.matches() && codigos != null) {
                codigos.add(sinCeros(c.group(1)));
                // Un número solo es el resto de las unidades por bulto cortadas ("216,0" / "0"), no descripción.
                String resto = c.group(2).strip();
                if (!resto.isEmpty() && !resto.matches("\\d+")) descripcion.append(' ').append(resto);
            }
        }
        if (codigos != null) renglones.add(renglon(codigos, descripcion, cabecera));
        if (renglones.isEmpty()) {
            throw new ValidacionNegocioException("El PDF no parece un remito del mayorista: no se encontraron productos");
        }
        return new Remito(numero, fecha, total, renglones);
    }

    private static Renglon renglon(Set<String> codigos, StringBuilder descripcion, String[] n) {
        return new Renglon(List.copyOf(codigos), descripcion.toString().strip(), numero(n[0]).intValue(),
                Integer.parseInt(n[1]), numero(n[2]), numero(n[3]));
    }

    /** "21.119.767,52" → 21119767.52 */
    static BigDecimal numero(String texto) {
        return new BigDecimal(texto.replace(".", "").replace(',', '.'));
    }

    /** Los códigos se comparan sin ceros adelante ("0000077903860" = "77903860"). */
    public static String sinCeros(String codigo) {
        String s = codigo.strip().replaceFirst("^0+", "");
        return s.isEmpty() ? "0" : s;
    }
}
