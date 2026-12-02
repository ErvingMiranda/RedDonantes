package ni.edu.uam.reddonantes.informes;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;

/**
 * Imagen de marca de los PDF. Si INFORMES_MARCA_URL apunta a una imagen pública (por ejemplo, en Supabase Storage),
 * se usa esa; si falta, no responde o no es PNG/JPEG, se usa la copia empaquetada en img/. Un informe nunca
 * falla por la imagen.
 */
public class MarcaInformes {

    public static final String VARIABLE_URL = "INFORMES_MARCA_URL";
    private static final String COPIA_LOCAL = "/ni/edu/uam/reddonantes/img/marca-informes.png";
    private static final int TAMANO_MAXIMO = 512 * 1024;
    private static final byte[] FIRMA_PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] FIRMA_JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final System.Logger REGISTRO = System.getLogger(MarcaInformes.class.getName());

    private final String url;
    private final HttpClient http;
    private final Duration plazo;

    public MarcaInformes() {
        this(System.getenv(VARIABLE_URL), Duration.ofSeconds(4));
    }

    public MarcaInformes(String url, Duration plazo) {
        this.url = url == null || url.isBlank() ? null : url.trim();
        this.plazo = plazo;
        this.http = HttpClient.newBuilder()
                .connectTimeout(plazo)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public Imagen obtener() {
        if (url != null) {
            try {
                return new Imagen(descargar(URI.create(url)), Origen.REMOTA);
            } catch (IOException | RuntimeException e) {
                REGISTRO.log(System.Logger.Level.WARNING, "No se pudo usar la imagen de " + VARIABLE_URL
                        + "; se usa la copia local. Motivo: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return new Imagen(copiaLocal(), Origen.LOCAL);
    }

    private byte[] descargar(URI uri) throws IOException, InterruptedException {
        String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!esquema.equals("https") && !esquema.equals("http")) {
            throw new IOException("la dirección no es http ni https");
        }
        HttpRequest peticion = HttpRequest.newBuilder(uri).timeout(plazo).GET().build();
        HttpResponse<InputStream> respuesta = http.send(peticion, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream cuerpo = respuesta.body()) {
            if (respuesta.statusCode() != 200) {
                throw new IOException("respuesta HTTP " + respuesta.statusCode());
            }
            byte[] datos = cuerpo.readNBytes(TAMANO_MAXIMO + 1);
            if (datos.length > TAMANO_MAXIMO) {
                throw new IOException("la imagen pasa de 512 KB");
            }
            if (!esImagen(datos)) {
                throw new IOException("el contenido no es PNG ni JPEG");
            }
            return datos;
        }
    }

    static boolean esImagen(byte[] datos) {
        return empiezaCon(datos, FIRMA_PNG) || empiezaCon(datos, FIRMA_JPEG);
    }

    private static boolean empiezaCon(byte[] datos, byte[] firma) {
        return datos.length > firma.length && Arrays.equals(datos, 0, firma.length, firma, 0, firma.length);
    }

    static byte[] copiaLocal() {
        try (InputStream entrada = MarcaInformes.class.getResourceAsStream(COPIA_LOCAL)) {
            if (entrada == null) {
                throw new IllegalStateException("Falta el recurso " + COPIA_LOCAL + " en la aplicación.");
            }
            return entrada.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public enum Origen { REMOTA, LOCAL }

    public record Imagen(byte[] datos, Origen origen) {
    }
}
