package ni.edu.uam.reddonantes.controller;

import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import ni.edu.uam.reddonantes.service.InformeService;
import ni.edu.uam.reddonantes.service.InformeService.InformePreparado;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;

import java.io.File;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

// Los tres informes se preparan en segundo plano y se abren en el visor si aún corresponden a la vista.
// El visor guarda el mismo PDF preparado cuando el operador elige un destino.
final class GeneracionPdf {

    @FunctionalInterface
    interface SelectorArchivo {
        /** Archivo elegido, o null si el operador canceló. */
        File elegir(Window ventana, String nombreSugerido);
    }

    private static final System.Logger REGISTRO = System.getLogger(GeneracionPdf.class.getName());
    private static File ultimaCarpeta;

    static final SelectorArchivo FILE_CHOOSER = (ventana, nombreSugerido) -> {
        FileChooser selector = new FileChooser();
        selector.setTitle("Guardar PDF");
        selector.setInitialFileName(nombreSugerido);
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Documento PDF (*.pdf)", "*.pdf"));
        if (ultimaCarpeta != null && ultimaCarpeta.isDirectory()) {
            selector.setInitialDirectory(ultimaCarpeta);
        }
        File elegido = selector.showSaveDialog(ventana);
        if (elegido != null) {
            ultimaCarpeta = elegido.getParentFile();
        }
        return elegido;
    };

    private GeneracionPdf() {
    }

    static void generar(Node origen, TareaSegundoPlano tareas, InformeService servicio, SelectorArchivo selector,
                        Callable<InformePreparado> preparar, BooleanSupplier vigente, Runnable volverAParametros,
                        Consumer<Boolean> ocupado, Consumer<String> informar, Consumer<Throwable> alFallar) {
        ocupado.accept(true);
        boolean[] salioDelModulo = {false};
        ChangeListener<Scene> cambioDeVista = (propiedad, antes, ahora) -> salioDelModulo[0] = true;
        origen.sceneProperty().addListener(cambioDeVista);
        Runnable terminar = () -> {
            origen.sceneProperty().removeListener(cambioDeVista);
            ocupado.accept(false);
        };
        BooleanSupplier puedeMostrar = () -> !salioDelModulo[0] && vigente.getAsBoolean();
        tareas.ejecutarConIndicador(preparar, informe -> {
            if (!puedeMostrar.getAsBoolean()) {
                terminar.run();
                return;
            }
            Window ventana = origen.getScene() == null ? null : origen.getScene().getWindow();
            try {
                new VistaPreviaPdf(ventana, informe, servicio, selector, terminar, informar, volverAParametros).mostrar();
            } catch (RuntimeException error) {
                terminar.run();
                alFallar.accept(error);
            }
        }, error -> {
            terminar.run();
            if (puedeMostrar.getAsBoolean()) {
                if (!(error instanceof ServicioException) && !(error instanceof ValidacionException)) {
                    REGISTRO.log(System.Logger.Level.ERROR, "Error inesperado al preparar un PDF", error);
                }
                alFallar.accept(error);
            }
        });
    }
}
