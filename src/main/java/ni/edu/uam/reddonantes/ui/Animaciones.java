package ni.edu.uam.reddonantes.ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.Transition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.util.Duration;

/**
 * Animaciones cortas de la interfaz. Solo cambian la opacidad y la posición de un nodo: nunca su contenido ni su
 * estado, así que el módulo funciona igual si se quitan.
 */
public final class Animaciones {

    private static final Duration ENTRADA_MODULO = Duration.millis(180);
    private static final Duration ENTRADA_VALORES = Duration.millis(250);
    private static final double DESPLAZAMIENTO_MODULO = 8;
    private static final String CLAVE = "reddonantes.animacion";

    private Animaciones() {
    }

    /** El módulo que se abre aparece con un fundido y sube unos píxeles. */
    public static void entrarModulo(Node vista) {
        FadeTransition fundido = new FadeTransition(ENTRADA_MODULO);
        fundido.setFromValue(0);
        fundido.setToValue(1);
        TranslateTransition subida = new TranslateTransition(ENTRADA_MODULO);
        subida.setFromY(DESPLAZAMIENTO_MODULO);
        subida.setToY(0);
        ParallelTransition entrada = new ParallelTransition(vista, fundido, subida);
        entrada.setInterpolator(Interpolator.EASE_OUT);
        reproducir(vista, entrada);
    }

    /** Los valores recién cargados aparecen con un fundido. */
    public static void aparecer(Node... nodos) {
        for (Node nodo : nodos) {
            FadeTransition fundido = new FadeTransition(ENTRADA_VALORES, nodo);
            fundido.setFromValue(0);
            fundido.setToValue(1);
            reproducir(nodo, fundido);
        }
    }

    // Si el nodo ya se estaba animando (por ejemplo, al cambiar rápido de módulo), se detiene esa animación y se
    // deja en su estado final antes de empezar la nueva.
    private static void reproducir(Node nodo, Transition animacion) {
        if (nodo.getProperties().get(CLAVE) instanceof Transition anterior) {
            anterior.stop();
        }
        nodo.setOpacity(1);
        nodo.setTranslateY(0);
        nodo.getProperties().put(CLAVE, animacion);
        animacion.setOnFinished(evento -> nodo.getProperties().remove(CLAVE, animacion));
        animacion.play();
    }
}
