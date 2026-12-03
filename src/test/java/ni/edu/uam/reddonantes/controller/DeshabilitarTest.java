package ni.edu.uam.reddonantes.controller;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import ni.edu.uam.reddonantes.ui.Deshabilitar;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeshabilitarTest {

    @BeforeAll
    static void iniciarJavaFx() {
        PruebasFx.iniciar();
    }

    @Test
    void mientrasLaFichaGuardaElFocoEsperaFueraYLuegoVuelveAlCampo() {
        Button menu = new Button("Inicio");
        TextField campo = new TextField();
        VBox ficha = new VBox(campo);
        VBox vista = new VBox(ficha);
        VBox raiz = new VBox(menu, vista);
        Scene escena = enFx(() -> new Scene(raiz));
        enFx(campo::requestFocus);

        enFx(() -> Deshabilitar.conservandoFoco(ficha, true));
        assertTrue(enFx(ficha::isDisable));
        assertSame(vista, enFx(escena::getFocusOwner));

        enFx(() -> Deshabilitar.conservandoFoco(ficha, false));
        assertSame(campo, enFx(escena::getFocusOwner));
    }

    @Test
    void siElFocoEstabaFueraDeLaFichaNoLoMueve() {
        Button menu = new Button("Inicio");
        VBox ficha = new VBox(new TextField());
        VBox raiz = new VBox(menu, new VBox(ficha));
        Scene escena = enFx(() -> new Scene(raiz));
        enFx(menu::requestFocus);

        enFx(() -> Deshabilitar.conservandoFoco(ficha, true));
        enFx(() -> Deshabilitar.conservandoFoco(ficha, false));
        assertSame(menu, enFx(escena::getFocusOwner));
    }
}
