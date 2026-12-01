package ni.edu.uam.reddonantes.service;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// La guarda de las pruebas que escriben: solo un PostgreSQL local declarado desechable, nunca Supabase.
class BaseDesechableTest {

    private static final String PRUEBA = "jdbc:postgresql://localhost:55432/reddonantes_prueba";
    private static final String TLS = "?sslmode=verify-full&sslrootcert=C:/pruebas/ca-local.crt";

    private static final List<String> URLS_DUDOSAS = Arrays.asList(
            null,
            "",
            // Supabase con «localhost» o «127.0.0.1» en otra parte de la URL.
            "jdbc:postgresql://aws-0-us-east-1.pooler.supabase.com:5432/postgres?sslmode=verify-full&ApplicationName=localhost",
            "jdbc:postgresql://db.ejemplo.supabase.co:5432/localhost?sslmode=verify-full",
            "jdbc:postgresql://db.ejemplo.supabase.co/postgres?sslrootcert=/127.0.0.1/ca.crt",
            // Parámetros con los que pgjdbc cambia el host real.
            "jdbc:postgresql://localhost:55432/reddonantes_prueba?host=db.ejemplo.supabase.co",
            "jdbc:postgresql://localhost:55432/reddonantes_prueba?sslmode=verify-full&PGHOST=db.ejemplo.supabase.co",
            "jdbc:postgresql://localhost:55432/reddonantes_prueba?service=supabase",
            // Hosts que solo empiezan como locales, varios hosts o usuario@host.
            "jdbc:postgresql://localhost.ejemplo.com:55432/reddonantes_prueba",
            "jdbc:postgresql://127.0.0.1.nip.io:55432/reddonantes_prueba",
            "jdbc:postgresql://localhost,db.ejemplo.supabase.co/reddonantes_prueba",
            "jdbc:postgresql://localhost@db.ejemplo.supabase.co/reddonantes_prueba",
            // Incompletas o mal escritas.
            "jdbc:postgresql://localhost:55432/",
            "jdbc:postgresql:reddonantes_prueba",
            "jdbc:postgresql://localhost:55432/reddonantes_prueba?",
            "jdbc:postgresql://localhost:55432/reddonantes_prueba?sslmode",
            " jdbc:postgresql://localhost:55432/reddonantes_prueba",
            "JDBC:POSTGRESQL://LOCALHOST:55432/reddonantes_prueba");

    @Test
    void aceptaLaMismaBaseLocalConLosParametrosDeTls() {
        assertTrue(BaseDesechable.permiteEscrituras(PRUEBA + TLS, PRUEBA));
        assertTrue(BaseDesechable.permiteEscrituras(PRUEBA, PRUEBA));
        assertTrue(BaseDesechable.permiteEscrituras("jdbc:postgresql://127.0.0.1:55433/rd" + TLS,
                "jdbc:postgresql://127.0.0.1:55433/rd"));
        assertTrue(BaseDesechable.permiteEscrituras("jdbc:postgresql://localhost/rd",
                "jdbc:postgresql://localhost:5432/rd"));
    }

    @Test
    void rechazaUnaBdUrlQueNoEsLocalSinDuda() {
        for (String url : URLS_DUDOSAS) {
            assertFalse(BaseDesechable.permiteEscrituras(url, PRUEBA), "BD_URL aceptada: " + url);
        }
    }

    @Test
    void exigeQueBdPruebaUrlDeclareEsaMismaBase() {
        List<String> urls = Arrays.asList(
                null,
                "",
                "jdbc:postgresql://localhost:55433/reddonantes_prueba",
                "jdbc:postgresql://localhost:55432/otra_base",
                "jdbc:postgresql://127.0.0.1:55432/reddonantes_prueba",
                "jdbc:postgresql://db.ejemplo.supabase.co:5432/reddonantes_prueba");
        for (String url : urls) {
            assertFalse(BaseDesechable.permiteEscrituras(PRUEBA + TLS, url), "BD_PRUEBA_URL aceptada: " + url);
        }
    }

    @Test
    void esLocalAplicaLaMismaReglaAUnaSolaUrl() {
        assertTrue(BaseDesechable.esLocal(PRUEBA + TLS));
        assertTrue(BaseDesechable.esLocal(PRUEBA));
        assertTrue(BaseDesechable.esLocal("jdbc:postgresql://127.0.0.1/rd"));
        for (String url : URLS_DUDOSAS) {
            assertFalse(BaseDesechable.esLocal(url), "URL aceptada como local: " + url);
        }
    }
}
