package ni.edu.uam.reddonantes.controller;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import ni.edu.uam.reddonantes.RedDonantesApplication;
import ni.edu.uam.reddonantes.model.Departamento;
import org.junit.jupiter.api.Assumptions;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.fail;

// Ayudas para probar las vistas sin base de datos: arrancan JavaFX, cargan el FXML con un controlador dado
// y ejecutan en el hilo de JavaFX. No se muestra ninguna ventana.
final class PruebasFx {

    private static final long PLAZO_MS = 10_000;
    private static boolean iniciado;

    private PruebasFx() {
    }

    // Sin entorno gráfico (por ejemplo, un servidor de CI sin pantalla) la prueba se omite en lugar de fallar.
    static synchronized void iniciar() {
        if (iniciado) {
            return;
        }
        try {
            CountDownLatch listo = new CountDownLatch(1);
            Platform.startup(listo::countDown);
            listo.await();
        } catch (IllegalStateException yaIniciado) {
            // Otra clase de prueba ya arrancó JavaFX en esta JVM.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (RuntimeException sinPantalla) {
            Assumptions.abort("JavaFX no puede arrancar aquí: " + sinPantalla.getMessage());
        }
        Platform.setImplicitExit(false);
        iniciado = true;
    }

    static Map<String, Object> cargarVista(String fxml, Object controlador) {
        return enFx(() -> {
            FXMLLoader cargador = new FXMLLoader(RedDonantesApplication.class.getResource(fxml));
            cargador.setControllerFactory(tipo -> controlador);
            Parent raiz = cargador.load();
            // En una escena y con el CSS aplicado, los controles tienen su skin, como en la ventana real: por
            // ejemplo, el onAction de un ComboBox lo dispara su skin al cambiar el valor.
            new Scene(raiz);
            raiz.applyCss();
            return cargador.getNamespace();
        });
    }

    static <T> T enFx(Callable<T> accion) {
        if (Platform.isFxApplicationThread()) {
            try {
                return accion.call();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        FutureTask<T> tarea = new FutureTask<>(accion);
        Platform.runLater(tarea);
        try {
            return tarea.get(PLAZO_MS, TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException r) {
                throw r;
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(e.getCause());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static void enFx(Runnable accion) {
        enFx(() -> {
            accion.run();
            return null;
        });
    }

    // Espera a que la condición se cumpla en el hilo de JavaFX. El plazo es solo una red de seguridad:
    // cada prueba espera un estado concreto, no un tiempo fijo.
    static void esperar(String queSeEspera, Callable<Boolean> condicion) {
        long limite = System.currentTimeMillis() + PLAZO_MS;
        while (System.currentTimeMillis() < limite) {
            if (enFx(condicion)) {
                return;
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        fail("No se cumplió a tiempo: " + queSeEspera);
    }

    static boolean visible(Map<String, Object> vista, String id) {
        return enFx(() -> {
            Node nodo = (Node) vista.get(id.startsWith("#") ? id.substring(1) : id);
            return nodo.isVisible() && nodo.isManaged();
        });
    }

    // El constructor y los campos de Departamento no son públicos: el catálogo solo se lee de la base.
    static Departamento departamento(int id, String nombre) {
        Departamento departamento = new Departamento() {
        };
        try {
            Field campoId = Departamento.class.getDeclaredField("id");
            campoId.setAccessible(true);
            campoId.set(departamento, id);
            Field campoNombre = Departamento.class.getDeclaredField("nombre");
            campoNombre.setAccessible(true);
            campoNombre.set(departamento, nombre);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return departamento;
    }

    // Lo que devuelve una consulta falsa cuando la prueba la responde o la hace fallar.
    static <T> T resultadoDe(CompletableFuture<T> respuesta) {
        try {
            return respuesta.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException r) {
                throw r;
            }
            throw e;
        }
    }
}
