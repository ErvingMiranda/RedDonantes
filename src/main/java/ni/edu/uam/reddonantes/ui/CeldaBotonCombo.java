package ni.edu.uam.reddonantes.ui;

import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;

/**
 * Celda para el botón de un ComboBox que vuelve a mostrar el promptText cuando el valor pasa a null.
 * Sin ella, JavaFX deja el botón en blanco si el ComboBox ya tuvo un valor.
 */
public class CeldaBotonCombo<T> extends ListCell<T> {
    private final ComboBox<T> combo;

    public CeldaBotonCombo(ComboBox<T> combo) {
        this.combo = combo;
    }

    @Override
    protected void updateItem(T valor, boolean vacia) {
        super.updateItem(valor, vacia);
        setText(vacia || valor == null ? combo.getPromptText() : combo.getConverter().toString(valor));
    }
}
