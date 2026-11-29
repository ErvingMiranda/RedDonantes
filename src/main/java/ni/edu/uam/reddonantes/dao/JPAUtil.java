package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

import java.util.HashMap;
import java.util.Map;

public final class JPAUtil {

    private static final String UNIDAD = "RedDonantesPU";
    private static volatile EntityManagerFactory fabrica;

    private JPAUtil() {
    }

    public static EntityManager crearEntityManager() {
        return obtenerFabrica().createEntityManager();
    }

    public static void cerrar() {
        EntityManagerFactory actual = fabrica;
        if (actual != null && actual.isOpen()) {
            actual.close();
        }
        fabrica = null;
    }

    private static EntityManagerFactory obtenerFabrica() {
        EntityManagerFactory actual = fabrica;
        if (actual == null) {
            synchronized (JPAUtil.class) {
                actual = fabrica;
                if (actual == null) {
                    actual = Persistence.createEntityManagerFactory(UNIDAD, propiedadesConexion());
                    fabrica = actual;
                }
            }
        }
        return actual;
    }

    // Credenciales solo desde el entorno: nunca en el repositorio, el JAR ni el instalador.
    private static Map<String, Object> propiedadesConexion() {
        String url = variable("BD_URL");
        if (!url.contains("sslmode=verify-full")) {
            throw new IllegalStateException(
                    "BD_URL debe incluir sslmode=verify-full y sslrootcert con el certificado de Supabase.");
        }
        Map<String, Object> propiedades = new HashMap<>();
        propiedades.put("jakarta.persistence.jdbc.url", url);
        propiedades.put("jakarta.persistence.jdbc.user", variable("BD_USER"));
        propiedades.put("jakarta.persistence.jdbc.password", variable("BD_PASSWORD"));
        return propiedades;
    }

    private static String variable(String nombre) {
        String valor = System.getenv(nombre);
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException("Falta la variable de entorno " + nombre + ".");
        }
        return valor;
    }
}
