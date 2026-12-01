package ni.edu.uam.reddonantes.integration;

import com.fasterxml.jackson.databind.JsonNode;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Feriados de Nicaragua de Nager.Date (https://date.nager.at), versión 3 de la API, sin clave de acceso.
// Pendiente técnico: Nager.Date anunció el fin de soporte de v3 para el 31 de enero de 2027. La v4 cambia el
// contrato y su respuesta gratuita no trae localName, así que migrar exige acordar antes qué nombre se muestra.
// Esa dependencia queda solo en esta clase.
public class ClienteFeriados {
    // Límite operativo: un intervalo de más años no se revisa, para no lanzar una consulta por cada año.
    public static final int MAXIMO_ANIOS = 3;
    private static final URI SERVICIO = URI.create("https://date.nager.at/api/v3/PublicHolidays/");

    private final URI servicio;
    private final ConsultaJson consulta;
    // Solo respuestas válidas: un año que falló se vuelve a consultar la próxima vez.
    private final Map<Integer, List<Feriado>> porAnio = new ConcurrentHashMap<>();

    public ClienteFeriados() {
        this(SERVICIO, Duration.ofSeconds(5), Duration.ofSeconds(10));
    }

    // Las pruebas apuntan a un servidor local y acortan los plazos.
    ClienteFeriados(URI servicio, Duration plazoConexion, Duration plazoRespuesta) {
        this.servicio = servicio;
        this.consulta = new ConsultaJson("feriados", plazoConexion, plazoRespuesta);
    }

    // Feriados entre inicio y fin, ambos incluidos, en orden de fecha. Una lista vacía significa que el servicio
    // respondió y no hay ninguno; si un año no se pudo consultar, sale ServicioExternoException.
    public List<Feriado> feriadosEntre(LocalDate inicio, LocalDate fin) {
        if (inicio == null || fin == null || fin.isBefore(inicio)) {
            throw new IllegalArgumentException("Las fechas están incompletas o el fin es anterior al inicio.");
        }
        if (fin.getYear() - inicio.getYear() >= MAXIMO_ANIOS) {
            throw new IllegalArgumentException("El intervalo abarca más de " + MAXIMO_ANIOS + " años.");
        }
        List<Feriado> enElIntervalo = new ArrayList<>();
        for (int anio = inicio.getYear(); anio <= fin.getYear(); anio++) {
            for (Feriado feriado : feriadosDe(anio)) {
                if (!feriado.fecha().isBefore(inicio) && !feriado.fecha().isAfter(fin)) {
                    enElIntervalo.add(feriado);
                }
            }
        }
        return enElIntervalo;
    }

    private List<Feriado> feriadosDe(int anio) {
        List<Feriado> guardados = porAnio.get(anio);
        if (guardados != null) {
            return guardados;
        }
        List<Feriado> leidos = leer(consulta.obtener(servicio.resolve(anio + "/NI")));
        porAnio.put(anio, leidos);
        return leidos;
    }

    private List<Feriado> leer(JsonNode json) {
        if (!json.isArray()) {
            throw consulta.respuestaIlegible(null);
        }
        List<Feriado> feriados = new ArrayList<>();
        for (JsonNode nodo : json) {
            // Nager.Date también lista días que no son de descanso: Authorities (solo instituciones) y
            // Observance (conmemoraciones). Se avisa solo de los Public. Sin "types", se toma como Public.
            JsonNode tipos = nodo.path("types");
            if (tipos.isArray() && !contiene(tipos, "Public")) {
                continue;
            }
            // "global" dice si es nacional; si faltara, se decide por "counties": sin regiones, es nacional.
            List<String> regiones = regiones(nodo.path("counties"));
            JsonNode global = nodo.path("global");
            boolean nacional = global.isBoolean() ? global.asBoolean() : regiones.isEmpty();
            feriados.add(new Feriado(fecha(nodo), nombre(nodo), nacional, regiones));
        }
        feriados.sort((uno, otro) -> uno.fecha().compareTo(otro.fecha()));
        return List.copyOf(feriados);
    }

    // Sin una fecha legible no se puede decir si el feriado cae en la campaña: la respuesta entera se rechaza.
    private LocalDate fecha(JsonNode nodo) {
        try {
            return LocalDate.parse(nodo.path("date").asText(""));
        } catch (DateTimeParseException e) {
            throw consulta.respuestaIlegible(e);
        }
    }

    // localName es el nombre en español. Si faltara, se usa el nombre que da el propio servicio, sin traducirlo.
    private static String nombre(JsonNode nodo) {
        for (String campo : List.of("localName", "name")) {
            JsonNode valor = nodo.path(campo);
            if (valor.isTextual() && !valor.asText().isBlank()) {
                return valor.asText().strip();
            }
        }
        return "feriado sin nombre";
    }

    private static List<String> regiones(JsonNode counties) {
        List<String> regiones = new ArrayList<>();
        for (JsonNode region : counties) {
            if (region.isTextual()) {
                regiones.add(region.asText());
            }
        }
        return List.copyOf(regiones);
    }

    private static boolean contiene(JsonNode lista, String valor) {
        for (JsonNode elemento : lista) {
            if (valor.equals(elemento.asText())) {
                return true;
            }
        }
        return false;
    }
}
