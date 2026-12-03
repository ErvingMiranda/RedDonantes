package ni.edu.uam.reddonantes.controller;

import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import ni.edu.uam.reddonantes.ui.Animaciones;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AnimacionesTest {

    @BeforeAll
    static void iniciarJavaFx() {
        PruebasFx.iniciar();
    }

    @Test
    void repetirUnaAnimacionNoDejaElNodoTransparenteNiDesplazado() {
        StackPane vista = new StackPane();
        Label valor = new Label("4");
        enFx(() -> {
            Animaciones.entrarModulo(vista);
            Animaciones.entrarModulo(vista);
            Animaciones.aparecer(valor);
            Animaciones.aparecer(valor);
        });
        esperar("fin de las animaciones", () -> enFx(() -> vista.getProperties().isEmpty()
                && valor.getProperties().isEmpty()));
        enFx(() -> {
            assertEquals(1.0, vista.getOpacity());
            assertEquals(0.0, vista.getTranslateY());
            assertEquals(1.0, valor.getOpacity());
            assertEquals("4", valor.getText());
        });
    }
}
