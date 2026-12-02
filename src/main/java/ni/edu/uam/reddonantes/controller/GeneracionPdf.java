package ni.edu.uam.reddonantes.controller;

import javafx.scene.Node;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import ni.edu.uam.reddonantes.service.InformeService;
import ni.edu.uam.reddonantes.service.InformeService.InformePreparado;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;

import java.io.File;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

// Flujo común de los tres PDF: se prepara en segundo plano, el operador elige el archivo con FileChooser y se
// guarda en segundo plano. Si cancela la elección, no se escribe nada. Quien llama deshabilita su botón mientras
// «ocupado» sea verdadero, para que un segundo clic no lance otro informe.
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
                        Callable<InformePreparado> preparar, Consumer<Boolean> ocupado,
                        Consumer<String> informar, Consumer<Throwable> alFallar) {
        Consumer<Throwable> fallar = error -> {
            if (!(error instanceof ServicioException) && !(error instanceof ValidacionException)) {
                REGISTRO.log(System.Logger.Level.ERROR, "Error inesperado al generar un PDF", error);
            }
            alFallar.accept(error);
        };
        ocupado.accept(true);
        tareas.ejecutarConIndicador(preparar, informe -> {
            Window ventana = origen.getScene() == null ? null : origen.getScene().getWindow();
            File elegido = selector.elegir(ventana, informe.nombreSugerido());
            if (elegido == null) {
                ocupado.accept(false);
                informar.accept("No se guardó el PDF: se canceló la elección del archivo.");
                return;
            }
            tareas.ejecutarConIndicador(() -> servicio.guardar(informe, elegido.toPath()), (Path guardado) -> {
                ocupado.accept(false);
                informar.accept(informe.descripcion() + " guardado en «" + guardado.getFileName() + "».");
            }, error -> {
                ocupado.accept(false);
                fallar.accept(error);
            });
        }, error -> {
            ocupado.accept(false);
            fallar.accept(error);
        });
    }
}
