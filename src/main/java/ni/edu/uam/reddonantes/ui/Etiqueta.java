package ni.edu.uam.reddonantes.ui;

import javafx.scene.control.Label;

/**
 * Texto y variante de color de una etiqueta de estado. Los decide el módulo que la muestra;
 * esta clase solo los presenta.
 */
public record Etiqueta(String texto, VarianteEtiqueta variante) {

    public Label crearLabel() {
        Label label = new Label();
        label.getStyleClass().add("etiqueta");
        aplicarA(label);
        return label;
    }

    /** Cambia el texto y la variante de un Label con la clase etiqueta, por ejemplo uno del FXML. */
    public void aplicarA(Label label) {
        label.setText(texto);
        for (VarianteEtiqueta otra : VarianteEtiqueta.values()) {
            label.getStyleClass().remove(otra.getClaseCss());
        }
        label.getStyleClass().add(variante.getClaseCss());
    }
}
