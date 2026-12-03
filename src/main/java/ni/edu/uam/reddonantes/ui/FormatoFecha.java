package ni.edu.uam.reddonantes.ui;

import javafx.scene.control.DatePicker;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/** Formato único de las fechas en la interfaz (dd/MM/yyyy), para las tablas y los DatePicker. */
public final class FormatoFecha {
    public static final String MENSAJE_INVALIDA = "Escriba una fecha válida (dd/mm/aaaa).";
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    // Al escribir se acepta el día y el mes con una cifra (2/12/2026) y se rechazan fechas imposibles (31/02/2026).
    private static final DateTimeFormatter LECTURA =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private FormatoFecha() {
    }

    public static String formatear(LocalDate fecha) {
        return fecha == null ? "" : FORMATO.format(fecha);
    }

    /**
     * Hace que el DatePicker muestre y lea las fechas con el mismo formato que las tablas. Lo que no es una fecha
     * deja el valor vacío; si el campo estaba vacío, el texto sigue a la vista y los formularios lo detectan con
     * {@link #tieneTextoInvalido(DatePicker)}.
     */
    public static void aplicarA(DatePicker selector) {
        selector.setConverter(new Conversor());
    }

    /** Pone la fecha (o ninguna) y descarta lo escrito antes, aunque no fuera una fecha. */
    public static void mostrar(DatePicker selector, LocalDate fecha) {
        selector.setValue(fecha);
        selector.getEditor().setText(formatear(fecha));
    }

    /** Lo escrito en el DatePicker aunque no se haya confirmado; null si está vacío. */
    public static LocalDate fechaEscrita(DatePicker selector) {
        return leer(selector.getEditor().getText());
    }

    public static boolean tieneTextoInvalido(DatePicker selector) {
        try {
            fechaEscrita(selector);
            return false;
        } catch (DateTimeParseException e) {
            return true;
        }
    }

    private static LocalDate leer(String texto) {
        return texto == null || texto.isBlank() ? null : LocalDate.parse(texto.strip(), LECTURA);
    }

    // El DatePicker confirma lo escrito al perder el foco. Con un conversor que lanza la excepción, una fecha
    // imposible quedaba sin capturar y el valor anterior seguía detrás del texto nuevo.
    private static final class Conversor extends StringConverter<LocalDate> {
        @Override
        public String toString(LocalDate fecha) {
            return formatear(fecha);
        }

        @Override
        public LocalDate fromString(String texto) {
            try {
                return leer(texto);
            } catch (DateTimeParseException e) {
                return null;
            }
        }
    }
}
