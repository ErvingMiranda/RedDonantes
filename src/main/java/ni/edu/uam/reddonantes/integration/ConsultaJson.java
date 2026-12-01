package ni.edu.uam.reddonantes.integration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

// GET de un JSON con plazos de conexión y de respuesta. Cualquier falla (red, tiempo, HTTP distinto de 200 o
// JSON ilegible) sale como ServicioExternoException: nunca como una respuesta vacía que parezca válida.
final class ConsultaJson {
    // Un JSON con texto sobrante al final también se rechaza.
    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private final String servicio;
    private final HttpClient http;
    private final Duration plazoRespuesta;

    ConsultaJson(String servicio, Duration plazoConexion, Duration plazoRespuesta) {
        this.servicio = servicio;
        this.plazoRespuesta = plazoRespuesta;
        this.http = HttpClient.newBuilder()
                .connectTimeout(plazoConexion)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    JsonNode obtener(URI uri) {
        HttpRequest peticion = HttpRequest.newBuilder(uri)
                .timeout(plazoRespuesta)
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> respuesta;
        try {
            respuesta = http.send(peticion, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new ServicioExternoException("El servicio de " + servicio + " tardó demasiado en responder.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServicioExternoException("Se canceló la consulta al servicio de " + servicio + ".", e);
        } catch (IOException e) {
            throw new ServicioExternoException("No se pudo completar la consulta al servicio de " + servicio
                    + ". Revise la conexión a Internet.", e);
        }
        int estado = respuesta.statusCode();
        if (estado == 429) {
            throw new ServicioExternoException("El servicio de " + servicio
                    + " recibió demasiadas consultas. Espere unos minutos e intente de nuevo.", null);
        }
        if (estado != 200) {
            throw new ServicioExternoException("El servicio de " + servicio + " respondió con un error (HTTP "
                    + estado + ").", null);
        }
        try {
            JsonNode json = JSON.readTree(respuesta.body());
            if (json == null || json.isMissingNode()) {
                throw respuestaIlegible(null);
            }
            return json;
        } catch (JsonProcessingException e) {
            throw respuestaIlegible(e);
        }
    }

    ServicioExternoException respuestaIlegible(Throwable causa) {
        return new ServicioExternoException("El servicio de " + servicio
                + " devolvió una respuesta que no se pudo leer.", causa);
    }
}
