package ni.edu.uam.reddonantes.ui;

import javafx.scene.control.TableCell;

/** Celda de tabla que muestra una {@link Etiqueta} con el texto y la variante que recibe. */
public class CeldaEtiqueta<S> extends TableCell<S, Etiqueta> {

    @Override
    protected void updateItem(Etiqueta etiqueta, boolean vacia) {
        super.updateItem(etiqueta, vacia);
        setText(null);
        setGraphic(vacia || etiqueta == null ? null : etiqueta.crearLabel());
    }
}
