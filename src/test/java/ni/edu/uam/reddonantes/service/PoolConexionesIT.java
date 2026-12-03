package ni.edu.uam.reddonantes.service;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.dao.JPAUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

// El pool tiene 3 conexiones. Con el pool interno de Hibernate, la cuarta operación simultánea fallaba en el acto;
// con HikariCP espera su turno. Solo lee (pg_sleep), así que puede correr contra Supabase o la base local.
@EnabledIfEnvironmentVariable(named = "BD_URL", matches = ".+")
class PoolConexionesIT {

    private static final int CONEXIONES = 3;

    @BeforeAll
    static void abrirFabrica() {
        new DonanteService().listarDepartamentos();
    }

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    @Test
    void elDobleDeOperacionesQueConexionesTerminaSinErrores() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(CONEXIONES * 2);
        try {
            CountDownLatch salida = new CountDownLatch(1);
            List<Future<?>> operaciones = new ArrayList<>();
            for (int i = 0; i < CONEXIONES * 2; i++) {
                operaciones.add(hilos.submit(() -> {
                    salida.await();
                    ocuparConexion(1, null);
                    return null;
                }));
            }
            salida.countDown();
            for (Future<?> operacion : operaciones) {
                operacion.get(30, TimeUnit.SECONDS);
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    // Las 3 conexiones quedan ocupadas más que los 10 s de espera (connectionTimeout): la cuarta operación no llega
    // a ejecutarse y el módulo recibe un mensaje propio, sin ofrecer «Reintentar» como en una desconexión.
    @Test
    void siNingunaConexionSeLiberaATiempoAvisaQueLaBaseEstaOcupada() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(CONEXIONES);
        try {
            CountDownLatch ocupadas = new CountDownLatch(CONEXIONES);
            List<Future<?>> retenidas = new ArrayList<>();
            for (int i = 0; i < CONEXIONES; i++) {
                retenidas.add(hilos.submit(() -> {
                    ocuparConexion(13, ocupadas);
                    return null;
                }));
            }
            ocupadas.await(30, TimeUnit.SECONDS);

            ServicioException error = assertThrows(ServicioException.class,
                    () -> new DonanteService().listarDepartamentos());
            assertFalse(error.isSinConexion());
            assertEquals("La base de datos está ocupada. Espere unos segundos e intente de nuevo.", error.getMessage());

            for (Future<?> retenida : retenidas) {
                retenida.get(30, TimeUnit.SECONDS);
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    // Al abrir la transacción Hibernate ya toma una conexión del pool; pg_sleep la mantiene ocupada.
    private static void ocuparConexion(double segundos, CountDownLatch tomada) {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            em.getTransaction().begin();
            if (tomada != null) {
                tomada.countDown();
            }
            em.createNativeQuery("SELECT 1 FROM pg_sleep(?1)").setParameter(1, segundos).getSingleResult();
            em.getTransaction().rollback();
        } finally {
            em.close();
        }
    }
}
