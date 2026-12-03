package ni.edu.uam.reddonantes.controller;

import javafx.scene.Scene;
import javafx.scene.control.DatePicker;
import javafx.scene.layout.StackPane;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormatoFechaTest {

    @BeforeAll
    static void iniciarJavaFx() {
        PruebasFx.iniciar();
    }

    // El DatePicker confirma lo escrito al perder el foco con commitValue(); antes, una fecha imposible lanzaba
    // DateTimeParseException sin capturar.
    @Test
    void enUnCampoVacioLaFechaImposibleSeSigueViendoYMostrarLaBorra() {
        DatePicker selector = selectorEnEscena();
        enFx(() -> {
            selector.getEditor().setText("31/02/1990");
            selector.commitValue();
        });
        assertNull(enFx(selector::getValue));
        assertEquals("31/02/1990", enFx(() -> selector.getEditor().getText()));
        assertTrue(enFx(() -> FormatoFecha.tieneTextoInvalido(selector)));

        enFx(() -> FormatoFecha.mostrar(selector, null));
        assertEquals("", enFx(() -> selector.getEditor().getText()));
        assertFalse(enFx(() -> FormatoFecha.tieneTextoInvalido(selector)));
    }

    // Al vaciarse el valor, JavaFX borraba el texto: el campo quedaba vacío y el formulario pedía la fecha en lugar
    // de decir que no era válida.
    @Test
    void sobreUnaFechaGuardadaLaFechaImposibleSeSigueViendoSinLaAnterior() {
        DatePicker selector = selectorEnEscena();
        enFx(() -> {
            FormatoFecha.mostrar(selector, LocalDate.of(1986, 2, 1));
            selector.getEditor().setText("31/02/1990");
            selector.commitValue();
        });
        assertNull(enFx(selector::getValue));
        assertEquals("31/02/1990", enFx(() -> selector.getEditor().getText()));
        assertTrue(enFx(() -> FormatoFecha.tieneTextoInvalido(selector)));

        enFx(() -> FormatoFecha.mostrar(selector, LocalDate.of(1986, 2, 1)));
        enFx(() -> FormatoFecha.mostrar(selector, null));
        assertEquals("", enFx(() -> selector.getEditor().getText()));
    }

    @Test
    void aceptaDiaYMesDeUnaCifraYElCampoVacio() {
        DatePicker selector = selectorEnEscena();
        enFx(() -> {
            selector.getEditor().setText("5/3/1990");
            selector.commitValue();
        });
        assertEquals(LocalDate.of(1990, 3, 5), enFx(selector::getValue));
        assertEquals("05/03/1990", enFx(() -> selector.getEditor().getText()));
        enFx(() -> {
            selector.getEditor().setText("  ");
            selector.commitValue();
        });
        assertNull(enFx(selector::getValue));
        assertFalse(enFx(() -> FormatoFecha.tieneTextoInvalido(selector)));
    }

    private static DatePicker selectorEnEscena() {
        return enFx(() -> {
            DatePicker selector = new DatePicker();
            FormatoFecha.aplicarA(selector);
            StackPane raiz = new StackPane(selector);
            new Scene(raiz);
            raiz.applyCss();
            return selector;
        });
    }
}
