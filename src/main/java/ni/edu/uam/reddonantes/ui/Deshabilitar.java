package ni.edu.uam.reddonantes.ui;

import javafx.scene.Node;
import javafx.scene.Parent;

/**
 * Deshabilita un contenedor, como la ficha mientras se guarda, sin que el foco salte al menú lateral. JavaFX pasa
 * el foco del control deshabilitado al siguiente que pueda recibirlo, y un Enter de más cambiaba de módulo.
 */
public final class Deshabilitar {

    private static final String FOCO_PREVIO = "reddonantes.focoPrevio";

    private Deshabilitar() {
    }

    /** Mientras está deshabilitado, el foco espera en el contenedor padre; al habilitarlo vuelve al control de antes. */
    public static void conservandoFoco(Node contenedor, boolean deshabilitado) {
        if (contenedor.isDisable() == deshabilitado) {
            return;
        }
        if (deshabilitado) {
            Node foco = contenedor.getScene() == null ? null : contenedor.getScene().getFocusOwner();
            Parent padre = contenedor.getParent();
            if (foco != null && padre != null && estaDentro(foco, contenedor)) {
                contenedor.getProperties().put(FOCO_PREVIO, foco);
                padre.requestFocus();
            }
            contenedor.setDisable(true);
            return;
        }
        contenedor.setDisable(false);
        if (contenedor.getProperties().remove(FOCO_PREVIO) instanceof Node foco && foco.getScene() == contenedor.getScene()) {
            foco.requestFocus();
        }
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
