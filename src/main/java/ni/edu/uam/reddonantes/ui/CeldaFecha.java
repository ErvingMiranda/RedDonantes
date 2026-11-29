package ni.edu.uam.reddonantes.ui;

import javafx.scene.control.TableCell;

import java.time.LocalDate;

/** Celda de tabla que muestra una fecha con {@link FormatoFecha} y ordena la columna por fecha, no por texto. */
public class CeldaFecha<S> extends TableCell<S, LocalDate> {

    @Override
    protected void updateItem(LocalDate fecha, boolean vacia) {
        super.updateItem(fecha, vacia);
        setText(vacia || fecha == null ? null : FormatoFecha.formatear(fecha));
    }
}
