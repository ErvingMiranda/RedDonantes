package ni.edu.uam.reddonantes.dao;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JPAUtilTest {

    private static final String BASE = "jdbc:postgresql://servidor.invalid:5432/postgres";

    @TempDir
    Path carpeta;

    @Test
    void aceptaVerifyFullConCertificadoExistenteEnRutaConEspacios() throws IOException {
        String url = BASE + "?sslmode=verify-full&sslrootcert=" + crearCertificado("Red de donantes");
        assertDoesNotThrow(() -> JPAUtil.validarUrl(url));
    }

    @Test
    void rechazaSslmodeRequire() throws IOException {
        String url = BASE + "?sslmode=require&sslrootcert=" + crearCertificado("certs");
        assertTrue(mensajeDeError(url).contains("sslmode=verify-full"));
    }

    @Test
    void rechazaUrlSinParametros() {
        assertTrue(mensajeDeError(BASE).contains("sslmode=verify-full"));
    }

    @Test
    void rechazaSiUnSslmodeRepetidoLoDebilita() throws IOException {
        String url = BASE + "?sslmode=verify-full&sslrootcert=" + crearCertificado("certs") + "&sslmode=require";
        assertTrue(mensajeDeError(url).contains("sslmode=verify-full"));
    }

    @Test
    void rechazaSslrootcertMalEscrito() throws IOException {
        String ruta = crearCertificado("certs");
        assertTrue(mensajeDeError(BASE + "?sslmode=verify-full&sslrootcert\\=" + ruta).contains("sslrootcert=<ruta>"));
        assertTrue(mensajeDeError(BASE + "?sslmode=verify-full&sslrootcert" + ruta).contains("sslrootcert=<ruta>"));
    }

    @Test
    void rechazaCertificadoInexistente() {
        String url = BASE + "?sslmode=verify-full&sslrootcert=" + carpeta.resolve("no-existe.crt").toString().replace('\\', '/');
        assertTrue(mensajeDeError(url).contains("No se encuentra el certificado"));
    }

    @Test
    void rechazaElMarcadorDeLaDocumentacion() {
        String url = BASE + "?sslmode=verify-full&sslrootcert=C:/Users/<usuario>/.reddonantes/prod-ca-2021.crt";
        assertTrue(mensajeDeError(url).contains("No se encuentra el certificado"));
    }

    private String crearCertificado(String subcarpeta) throws IOException {
        Path certificado = Files.createDirectories(carpeta.resolve(subcarpeta)).resolve("prod-ca-2021.crt");
        Files.writeString(certificado, "certificado ficticio");
        return certificado.toString().replace('\\', '/');
    }

    private static String mensajeDeError(String url) {
        return assertThrows(IllegalStateException.class, () -> JPAUtil.validarUrl(url)).getMessage();
    }
}
