package ni.edu.uam.reddonantes.ui;

import javafx.scene.control.DatePicker;
import javafx.util.converter.LocalDateStringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

/** Formato único de las fechas en la interfaz (dd/MM/yyyy), para las tablas y los DatePicker. */
public final class FormatoFecha {
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    // Al escribir se acepta el día y el mes con una cifra (2/12/2026) y se rechazan fechas imposibles (31/02/2026).
    private static final DateTimeFormatter LECTURA =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private FormatoFecha() {
    }

    public static String formatear(LocalDate fecha) {
        return fecha == null ? "" : FORMATO.format(fecha);
    }

    /** Hace que el DatePicker muestre y lea las fechas con el mismo formato que las tablas. */
    public static void aplicarA(DatePicker selector) {
        selector.setConverter(new LocalDateStringConverter(FORMATO, LECTURA));
    }
}
