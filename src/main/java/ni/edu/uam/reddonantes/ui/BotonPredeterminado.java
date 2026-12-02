package ni.edu.uam.reddonantes.ui;

import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;

/** Hace que Enter active un botón solo mientras el foco está dentro de un contenedor, como la ficha de una vista. */
public final class BotonPredeterminado {

    private BotonPredeterminado() {
    }

    // No se usa focusWithin: después de escribir en un DatePicker se queda en true aunque el foco salga del
    // contenedor, y Enter guardaría desde los filtros o la tabla. Se mira el nodo que de verdad tiene el foco.
    public static void soloDentroDe(Button boton, Node contenedor) {
        contenedor.sceneProperty().addListener((propiedad, antes, escena) -> enlazar(boton, contenedor, escena));
        enlazar(boton, contenedor, contenedor.getScene());
    }

    private static void enlazar(Button boton, Node contenedor, Scene escena) {
        boton.defaultButtonProperty().unbind();
        if (escena == null) {
            boton.setDefaultButton(false);
            return;
        }
        boton.defaultButtonProperty().bind(Bindings.createBooleanBinding(
                () -> estaDentro(escena.getFocusOwner(), contenedor), escena.focusOwnerProperty()));
    }

    private static boolean estaDentro(Node nodo, Node contenedor) {
        for (Node actual = nodo; actual != null; actual = actual.getParent()) {
            if (actual == contenedor) {
                return true;
            }
        }
        return false;
    }
}
