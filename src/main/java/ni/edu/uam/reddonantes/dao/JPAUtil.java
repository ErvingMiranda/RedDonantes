package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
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

    public static synchronized void cerrar() {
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
        validarUrl(url);
        Map<String, Object> propiedades = new HashMap<>();
        propiedades.put("jakarta.persistence.jdbc.url", url);
        propiedades.put("jakarta.persistence.jdbc.user", variable("BD_USER"));
        propiedades.put("jakarta.persistence.jdbc.password", variable("BD_PASSWORD"));
        return propiedades;
    }

    // Con require la conexión se cifra, pero aceptaría un servidor suplantado; por eso se exige verify-full.
    static void validarUrl(String url) {
        Map<String, String> parametros = parametrosUrl(url);
        if (!"verify-full".equals(parametros.get("sslmode"))) {
            throw new ConfiguracionBDException(
                    "BD_URL debe usar sslmode=verify-full para verificar el certificado y el nombre del servidor.");
        }
        String certificado = parametros.get("sslrootcert");
        if (certificado == null || certificado.isBlank()) {
            throw new ConfiguracionBDException(
                    "BD_URL debe incluir sslrootcert=<ruta> con el certificado raíz de Supabase.");
        }
        if (!existeArchivo(certificado)) {
            throw new ConfiguracionBDException("No se encuentra el certificado indicado en sslrootcert: " + certificado);
        }
    }

    // Una ruta con caracteres no válidos (por ejemplo, el marcador <usuario> de la documentación) cuenta como inexistente.
    private static boolean existeArchivo(String ruta) {
        try {
            return Files.isRegularFile(Path.of(ruta));
        } catch (InvalidPathException e) {
            return false;
        }
    }

    // Se leen igual que el driver: pares separados por &, valor decodificado y, si se repite, gana el último.
    private static Map<String, String> parametrosUrl(String url) {
        Map<String, String> parametros = new HashMap<>();
        int inicio = url.indexOf('?');
        if (inicio < 0) {
            return parametros;
        }
        for (String par : url.substring(inicio + 1).split("&")) {
            int igual = par.indexOf('=');
            if (igual > 0) {
                String valor = URLDecoder.decode(par.substring(igual + 1), StandardCharsets.UTF_8);
                parametros.put(par.substring(0, igual), valor);
            }
        }
        return parametros;
    }

    private static String variable(String nombre) {
        String valor = System.getenv(nombre);
        if (valor == null || valor.isBlank()) {
            throw new ConfiguracionBDException("Falta la variable de entorno " + nombre + ".");
        }
        return valor;
    }
}
