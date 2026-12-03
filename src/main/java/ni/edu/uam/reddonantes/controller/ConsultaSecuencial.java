package ni.edu.uam.reddonantes.controller;

import java.util.function.Consumer;
import java.util.function.Function;

// Se usa desde JavaFX. Conserva una sola consulta activa y solo la última intención en espera.
final class ConsultaSecuencial<K, V> {

    private final TareaSegundoPlano tareas;
    private final Function<K, V> consultar;
    private final Consumer<V> mostrar;
    private final Consumer<Throwable> mostrarError;
    private Solicitud<K> activa;
    private Solicitud<K> deseada;

    ConsultaSecuencial(TareaSegundoPlano tareas, Function<K, V> consultar,
                       Consumer<V> mostrar, Consumer<Throwable> mostrarError) {
        this.tareas = tareas;
        this.consultar = consultar;
        this.mostrar = mostrar;
        this.mostrarError = mostrarError;
    }

    void solicitar(K clave) {
        if (deseada != null && deseada.clave().equals(clave)) {
            return;
        }
        deseada = new Solicitud<>(clave);
        if (activa == null) {
            iniciar();
        }
    }

    // Después de invalidar, solicitar la misma clave inicia otra consulta cuando termina la activa.
    void invalidar() {
        deseada = null;
    }

    private void iniciar() {
        Solicitud<K> solicitud = deseada;
        activa = solicitud;
        tareas.ejecutarConIndicador(() -> consultar.apply(solicitud.clave()),
                resultado -> terminar(solicitud, () -> mostrar.accept(resultado)),
                error -> terminar(solicitud, () -> mostrarError.accept(error)));
    }

    private void terminar(Solicitud<K> solicitud, Runnable mostrarResultado) {
        activa = null;
        if (solicitud == deseada) {
            deseada = null;
            mostrarResultado.run();
        } else if (deseada != null) {
            iniciar();
        }
    }

    private record Solicitud<K>(K clave) {
    }
}
