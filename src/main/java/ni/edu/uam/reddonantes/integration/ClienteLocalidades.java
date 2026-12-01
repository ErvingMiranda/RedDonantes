package ni.edu.uam.reddonantes.integration;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Búsqueda de localidades de Nicaragua en la API de geocodificación de Open-Meteo
// (https://open-meteo.com/en/docs/geocoding-api). Sin clave de acceso.
public class ClienteLocalidades {
    public static final int LARGO_MAXIMO = 100;
    private static final URI SERVICIO = URI.create("https://geocoding-api.open-meteo.com/v1/search");
    private static final BigDecimal LATITUD_MAXIMA = BigDecimal.valueOf(90);
    private static final BigDecimal LONGITUD_MAXIMA = BigDecimal.valueOf(180);

    // Otras formas en que se nombra a las regiones autónomas (nombres anteriores a 2014 y siglas oficiales),
    // ya sin tildes ni prefijo. Solo se usan para reconocerlas; los nombres válidos son los del catálogo (V003).
    private static final Map<String, String> REGIONES = Map.of(
            "atlantico norte", "costa caribe norte",
            "raan", "costa caribe norte",
            "raccn", "costa caribe norte",
            "atlantico sur", "costa caribe sur",
            "raas", "costa caribe sur",
            "raccs", "costa caribe sur");

    private final URI servicio;
    private final ConsultaJson consulta;

    public ClienteLocalidades() {
        this(SERVICIO, Duration.ofSeconds(5), Duration.ofSeconds(10));
    }

    // Las pruebas apuntan a un servidor local y acortan los plazos.
    ClienteLocalidades(URI servicio, Duration plazoConexion, Duration plazoRespuesta) {
        this.servicio = servicio;
        this.consulta = new ConsultaJson("localidades", plazoConexion, plazoRespuesta);
    }

    // Hasta 10 localidades en el orden de Open-Meteo. Una lista vacía significa que el servicio respondió sin
    // coincidencias; cualquier falla sale como ServicioExternoException.
    public List<Localidad> buscar(String texto) {
        String nombre = texto == null ? "" : texto.strip();
        if (nombre.isEmpty() || nombre.length() > LARGO_MAXIMO) {
            throw new IllegalArgumentException("El texto a buscar debe tener entre 1 y " + LARGO_MAXIMO + " caracteres.");
        }
        URI uri = URI.create(servicio + "?name=" + codificar(nombre)
                + "&count=10&language=es&format=json&countryCode=NI");
        JsonNode json = consulta.obtener(uri);
        if (!json.isObject()) {
            throw consulta.respuestaIlegible(null);
        }
        // Open-Meteo omite "results" cuando no hay coincidencias.
        JsonNode resultados = json.path("results");
        if (resultados.isMissingNode() || resultados.isNull()) {
            return List.of();
        }
        if (!resultados.isArray()) {
            throw consulta.respuestaIlegible(null);
        }
        List<Localidad> localidades = new ArrayList<>();
        for (JsonNode resultado : resultados) {
            Localidad localidad = leer(resultado);
            if (localidad != null) {
                localidades.add(localidad);
            }
        }
        return localidades;
    }

    // Un resultado sin nombre, de otro país o con coordenadas ausentes o fuera de rango se descarta: no se puede
    // elegir sin que la campaña quede con una ubicación dudosa.
    private static Localidad leer(JsonNode resultado) {
        String nombre = texto(resultado, "name");
        String pais = texto(resultado, "country_code");
        BigDecimal latitud = coordenada(resultado.path("latitude"), LATITUD_MAXIMA);
        BigDecimal longitud = coordenada(resultado.path("longitude"), LONGITUD_MAXIMA);
        if (nombre == null || (pais != null && !pais.equals("NI")) || latitud == null || longitud == null) {
            return null;
        }
        return new Localidad(nombre, texto(resultado, "admin2"), texto(resultado, "admin1"), latitud, longitud);
    }

    private static String texto(JsonNode nodo, String campo) {
        JsonNode valor = nodo.path(campo);
        return valor.isTextual() && !valor.asText().isBlank() ? valor.asText().strip() : null;
    }

    // numeric(9,6) en campania: se redondea a 6 decimales.
    private static BigDecimal coordenada(JsonNode valor, BigDecimal maximo) {
        if (!valor.isNumber()) {
            return null;
        }
        BigDecimal numero = valor.decimalValue().setScale(6, RoundingMode.HALF_UP);
        return numero.abs().compareTo(maximo) <= 0 ? numero : null;
    }

    // Espacios como %20 y no como +, que es la forma de los formularios y no la de una URI.
    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
    }

    // Si el admin1 de Open-Meteo («Departamento de León», «Costa Caribe Sur», «Región Autónoma del Atlántico
    // Norte»...) es el departamento del catálogo con ese nombre. Compara sin mayúsculas, tildes ni el prefijo
    // administrativo. Cualquier otro nombre no corresponde a ninguno y el operador elige el departamento.
    public static boolean mismoDepartamento(String admin1, String nombreCatalogo) {
        String clave = clave(admin1);
        return clave != null && clave.equals(clave(nombreCatalogo));
    }

    private static String clave(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return null;
        }
        String texto = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z]+", " ")
                .strip()
                .replaceFirst("^(departamento|region autonoma) (de la |del |de )?", "");
        return REGIONES.getOrDefault(texto, texto);
    }
}
