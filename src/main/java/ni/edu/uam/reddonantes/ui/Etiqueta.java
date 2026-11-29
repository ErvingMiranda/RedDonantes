package ni.edu.uam.reddonantes.ui;

import javafx.scene.control.Label;

/**
 * Texto y variante de color de una etiqueta de estado. Los decide el módulo que la muestra;
 * esta clase solo los presenta.
 */
public record Etiqueta(String texto, VarianteEtiqueta variante) {

    public Label crearLabel() {
        Label label = new Label(texto);
        label.getStyleClass().addAll("etiqueta", variante.getClaseCss());
        return label;
    }
}
