package ni.edu.uam.reddonantes.ui;

import javafx.application.Platform;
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
     * deja el valor vacío y el texto a la vista, también si antes había una fecha, y los formularios lo detectan
     * con {@link #tieneTextoInvalido(DatePicker)}.
     */
    public static void aplicarA(DatePicker selector) {
        Conversor conversor = new Conversor();
        selector.setConverter(conversor);
        // Cuando el valor pasa a vacío, JavaFX borra el texto del campo. Si fue porque lo escrito no era una fecha,
        // se vuelve a poner después, para que se vea qué corregir y no parezca que faltaba la fecha.
        selector.valueProperty().addListener((propiedad, antes, ahora) -> {
            String rechazado = conversor.rechazado;
            conversor.rechazado = null;
            if (ahora == null && rechazado != null) {
                Platform.runLater(() -> {
                    if (selector.getValue() == null && selector.getEditor().getText().isEmpty()) {
                        selector.getEditor().setText(rechazado);
                    }
                });
            }
        });
    }

    /** Pone la fecha (o ninguna) y descarta lo escrito antes, aunque no fuera una fecha. */
    public static void mostrar(DatePicker selector, LocalDate fecha) {
        if (selector.getConverter() instanceof Conversor conversor) {
            conversor.rechazado = null;
        }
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
        private String rechazado;

        @Override
        public String toString(LocalDate fecha) {
            return formatear(fecha);
        }

        @Override
        public LocalDate fromString(String texto) {
            try {
                rechazado = null;
                return leer(texto);
            } catch (DateTimeParseException e) {
                rechazado = texto;
                return null;
            }
        }
    }
}
