package ni.edu.uam.reddonantes.informes;

import net.sf.jasperreports.engine.JRPrintElement;
import net.sf.jasperreports.engine.JRPrintFrame;
import net.sf.jasperreports.engine.JRPrintImage;
import net.sf.jasperreports.engine.JRPrintPage;
import net.sf.jasperreports.engine.JRPrintText;
import net.sf.jasperreports.engine.JasperPrint;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Lee lo que quedó impreso en cada página de un informe ya llenado, en orden de lectura (arriba abajo, izquierda
// derecha). Así las pruebas comparan el contenido sin depender de un extractor de texto de PDF.
public final class TextoInforme {

    private TextoInforme() {
    }

    public static List<String> pagina(JasperPrint impresion, int indice) {
        List<Pieza> piezas = new ArrayList<>();
        recorrer(impresion.getPages().get(indice).getElements(), 0, 0, piezas);
        piezas.sort(Comparator.comparingInt(Pieza::y).thenComparingInt(Pieza::x));
        return piezas.stream().map(Pieza::texto).toList();
    }

    public static List<String> todo(JasperPrint impresion) {
        List<String> textos = new ArrayList<>();
        for (int indice = 0; indice < impresion.getPages().size(); indice++) {
            textos.addAll(pagina(impresion, indice));
        }
        return textos;
    }

    public static String unido(JasperPrint impresion) {
        return String.join("\n", todo(impresion));
    }

    public static long imagenes(JRPrintPage pagina) {
        return pagina.getElements().stream()
                .filter(elemento -> elemento instanceof JRPrintImage imagen && imagen.getRenderer() != null)
                .count();
    }

    // Un PDF válido empieza con %PDF- y lleva la fuente DejaVu incrustada (tildes y «−»).
    public static boolean esPdfConDejaVu(byte[] pdf) {
        String bytes = new String(pdf, StandardCharsets.ISO_8859_1);
        return bytes.startsWith("%PDF-") && bytes.stripTrailing().endsWith("%%EOF")
                && bytes.contains("DejaVuSans") && bytes.contains("/FontFile2");
    }

    private static void recorrer(List<JRPrintElement> elementos, int x, int y, List<Pieza> piezas) {
        for (JRPrintElement elemento : elementos) {
            if (elemento instanceof JRPrintFrame marco) {
                recorrer(marco.getElements(), x + marco.getX(), y + marco.getY(), piezas);
            } else if (elemento instanceof JRPrintText texto && texto.getFullText() != null) {
                piezas.add(new Pieza(x + texto.getX(), y + texto.getY(), texto.getFullText()));
            }
        }
    }

    private record Pieza(int x, int y, String texto) {
    }
}
