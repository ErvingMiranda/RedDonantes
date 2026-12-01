package ni.edu.uam.reddonantes.controller;

import javafx.concurrent.Task;

import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

// Ejecuta una operación lenta (BD, HTTP, PDF) fuera del hilo de JavaFX. El resultado o el error
// se entregan de vuelta en el hilo de JavaFX, donde ya se puede tocar la vista.
final class TareaSegundoPlano {

    private final Consumer<Boolean> mostrarCarga;
    private int pendientes;

    TareaSegundoPlano(Consumer<Boolean> mostrarCarga) {
        this.mostrarCarga = mostrarCarga;
    }

    /** Mantiene visible el indicador de esta vista hasta que termine su última tarea de BD. */
    <T> void ejecutarConIndicador(Callable<T> operacion, Consumer<T> alTerminar, Consumer<Throwable> alFallar) {
        pendientes++;
        mostrarCarga.accept(true);
        ejecutar(operacion, resultado -> {
            terminar();
            alTerminar.accept(resultado);
        }, error -> {
            terminar();
            alFallar.accept(error);
        });
    }

    private void terminar() {
        pendientes--;
        mostrarCarga.accept(pendientes > 0);
    }

    static <T> void ejecutar(Callable<T> operacion, Consumer<T> alTerminar, Consumer<Throwable> alFallar) {
        Task<T> tarea = new Task<>() {
            @Override
            protected T call() throws Exception {
                return operacion.call();
            }
        };
        tarea.setOnSucceeded(evento -> alTerminar.accept(tarea.getValue()));
        tarea.setOnFailed(evento -> alFallar.accept(tarea.getException()));
        // Una cancelación también termina la tarea: quien cuenta las pendientes debe enterarse.
        tarea.setOnCancelled(evento -> alFallar.accept(new CancellationException("La operación se canceló.")));

        // Daemon: si la red se queda colgada, cerrar la ventana igual termina la aplicación.
        Thread hilo = new Thread(tarea, "reddonantes-segundo-plano");
        hilo.setDaemon(true);
        hilo.start();
    }
}
