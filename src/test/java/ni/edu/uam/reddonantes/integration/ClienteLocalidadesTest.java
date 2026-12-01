package ni.edu.uam.reddonantes.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Cliente de Open-Meteo contra un servidor local: sin Internet. Las respuestas copian la forma de las reales
// (consultadas el 30 nov 2026), con los campos que usa la aplicación.
class ClienteLocalidadesTest {

    private static final String LEON = """
            {"results":[
              {"id":3618030,"name":"León","latitude":12.43527,"longitude":-86.87862,"feature_code":"PPLA",
               "country_code":"NI","country":"Nicaragua","admin1":"Departamento de León"},
              {"id":3618483,"name":"La Leonesa","latitude":12.93065,"longitude":-85.8318,"feature_code":"PPL",
               "country_code":"NI","country":"Nicaragua","admin1":"Departamento de Matagalpa",
               "admin2":"Municipio de San Ramón"}
            ],"generationtime_ms":0.27}""";

    // Los 17 nombres del catálogo de PostgreSQL (V003).
    private static final List<String> CATALOGO = List.of("Boaco", "Carazo", "Chinandega", "Chontales", "Estelí",
            "Granada", "Jinotega", "León", "Madriz", "Managua", "Masaya", "Matagalpa", "Nueva Segovia",
            "Río San Juan", "Rivas", "Costa Caribe Norte", "Costa Caribe Sur");

    private ServidorHttpFalso servidor;

    @AfterEach
    void cerrar() throws IOException {
        if (servidor != null) {
            servidor.close();
        }
    }

    // ------------------------------------------------------------------ petición

    @Test
    void construyeLaPeticionConLosParametrosDocumentados() throws IOException {
        ClienteLocalidades cliente = clienteQueResponde(destino -> ServidorHttpFalso.json(200, LEON));

        cliente.buscar("  León  ");

        assertEquals("/v1/search?name=Le%C3%B3n&count=10&language=es&format=json&countryCode=NI",
                servidor.destino(0));
    }

    @Test
    void codificaEspaciosTildesYCaracteresEspeciales() throws IOException {
        ClienteLocalidades cliente = clienteQueResponde(destino -> ServidorHttpFalso.json(200, "{}"));

        cliente.buscar("San José de los Remates");
        cliente.buscar("Ñ&count=1#?+/");

        assertTrue(servidor.destino(0).startsWith("/v1/search?name=San%20Jos%C3%A9%20de%20los%20Remates&count=10&"));
        assertTrue(servidor.destino(1).startsWith("/v1/search?name=%C3%91%26count%3D1%23%3F%2B%2F&count=10&"),
                "Los signos del texto no deben cambiar los demás parámetros: " + servidor.destino(1));
    }

    @Test
    void unTextoVacioOMuyLargoNoConsulta() throws IOException {
        ClienteLocalidades cliente = clienteQueResponde(destino -> ServidorHttpFalso.json(200, LEON));

        assertThrows(IllegalArgumentException.class, () -> cliente.buscar("   "));
        assertThrows(IllegalArgumentException.class, () -> cliente.buscar(null));
        assertThrows(IllegalArgumentException.class, () -> cliente.buscar("a".repeat(ClienteLocalidades.LARGO_MAXIMO + 1)));
        assertTrue(servidor.peticiones.isEmpty());
    }

    // ------------------------------------------------------------------ respuestas

    @Test
    void leeLosResultadosEnElOrdenDelServicio() throws IOException {
        List<Localidad> localidades = clienteQueResponde(destino -> ServidorHttpFalso.json(200, LEON)).buscar("León");

        assertEquals(2, localidades.size());
        Localidad leon = localidades.get(0);
        assertEquals("León", leon.nombre());
        assertEquals("Departamento de León", leon.departamento());
        assertNull(leon.municipio());
        assertEquals(new BigDecimal("12.435270"), leon.latitud());
        assertEquals(new BigDecimal("-86.878620"), leon.longitud());
        assertEquals("Municipio de San Ramón", localidades.get(1).municipio());
    }

    @Test
    void elTextoDeLaListaDistingueLocalidadesHomonimas() {
        Localidad una = new Localidad("Bluefields Bluff", null, "Costa Caribe Sur",
                new BigDecimal("11.994700"), new BigDecimal("-83.690380"));
        Localidad otra = new Localidad("Bluefields Bluff", "Bluefields", "Costa Caribe Sur",
                new BigDecimal("11.992640"), new BigDecimal("-83.687900"));
        Localidad conPrefijos = new Localidad("La Leonesa", "Municipio de San Ramón", "Departamento de Matagalpa",
                new BigDecimal("12.930650"), new BigDecimal("-85.831800"));

        assertEquals("Bluefields Bluff · Costa Caribe Sur", una.toString());
        assertEquals("Bluefields Bluff · Bluefields, Costa Caribe Sur", otra.toString());
        assertEquals("La Leonesa · San Ramón, Matagalpa", conPrefijos.toString());
        assertEquals("Bluefields Bluff · Costa Caribe Sur (11.9947, -83.6904)", una.detalle());
    }

    @Test
    void sinCoincidenciasDevuelveUnaListaVacia() throws IOException {
        // Así responde Open-Meteo cuando no encuentra nada: sin el campo "results".
        ClienteLocalidades cliente = clienteQueResponde(destino -> ServidorHttpFalso.json(200,
                "{\"generationtime_ms\":0.05}"));

        assertTrue(cliente.buscar("zzzqqq").isEmpty());
    }

    @Test
    void descartaResultadosConCoordenadasInvalidasOIncompletas() throws IOException {
        String cuerpo = """
                {"results":[
                  {"name":"Sin longitud","latitude":12.1,"admin1":"Managua"},
                  {"name":"Latitud fuera de rango","latitude":95.0,"longitude":-86.2,"admin1":"Managua"},
                  {"name":"Longitud fuera de rango","latitude":12.1,"longitude":-181.0,"admin1":"Managua"},
                  {"name":"Coordenadas como texto","latitude":"12.1","longitude":"-86.2","admin1":"Managua"},
                  {"name":"Otro país","latitude":10.0,"longitude":-84.0,"country_code":"CR","admin1":"Guanacaste"},
                  {"latitude":12.1,"longitude":-86.2,"admin1":"Managua"},
                  {"name":"Válida","latitude":12.1364,"longitude":-86.2514,"country_code":"NI","admin1":"Managua"},
                  {"name":"En el límite","latitude":-90,"longitude":180}
                ]}""";
        List<Localidad> localidades = clienteQueResponde(destino -> ServidorHttpFalso.json(200, cuerpo)).buscar("x");

        assertEquals(List.of("Válida", "En el límite"), localidades.stream().map(Localidad::nombre).toList());
        assertEquals(new BigDecimal("12.136400"), localidades.get(0).latitud());
        assertNull(localidades.get(1).departamento(), "Sin admin1, el departamento queda para el operador");
    }

    @Test
    void redondeaLasCoordenadasALaEscalaDeLaBase() throws IOException {
        String cuerpo = "{\"results\":[{\"name\":\"Precisa\",\"latitude\":12.12345678,\"longitude\":-86.98765449}]}";

        Localidad localidad = clienteQueResponde(destino -> ServidorHttpFalso.json(200, cuerpo)).buscar("x").get(0);

        assertEquals(new BigDecimal("12.123457"), localidad.latitud());
        assertEquals(new BigDecimal("-86.987654"), localidad.longitud());
    }

    // ------------------------------------------------------------------ departamentos

    @Test
    void reconoceElDepartamentoConPrefijoAdministrativo() {
        assertEquals("León", enElCatalogo("Departamento de León"));
        assertEquals("Río San Juan", enElCatalogo("Departamento de Río San Juan"));
        assertEquals("Estelí", enElCatalogo("ESTELI"));
        assertEquals("Managua", enElCatalogo("  managua "));
    }

    @Test
    void reconoceLasRegionesAutonomasPorSusNombresConocidos() {
        for (String norte : List.of("Costa Caribe Norte", "Región Autónoma de la Costa Caribe Norte",
                "Región Autónoma del Atlántico Norte", "Atlántico Norte", "RACCN", "RAAN")) {
            assertEquals("Costa Caribe Norte", enElCatalogo(norte), norte);
        }
        for (String sur : List.of("Costa Caribe Sur", "Región Autónoma de la Costa Caribe Sur",
                "Región Autónoma del Atlántico Sur", "Atlántico Sur", "RACCS", "RAAS")) {
            assertEquals("Costa Caribe Sur", enElCatalogo(sur), sur);
        }
    }

    @Test
    void unDepartamentoDesconocidoNoCorrespondeANinguno() {
        for (String desconocido : Arrays.asList("Guanacaste", "Zelaya", "Departamento", "Costa Caribe", "León Viejo",
                "", null)) {
            assertNull(enElCatalogo(desconocido), String.valueOf(desconocido));
        }
    }

    @Test
    void cadaNombreDelCatalogoCorrespondeSoloASiMismo() {
        for (String nombre : CATALOGO) {
            assertEquals(nombre, enElCatalogo(nombre));
        }
    }

    // ------------------------------------------------------------------ fallas

    @Test
    void unaRespuestaHttp400429O500EsUnErrorConMensaje() throws IOException {
        ClienteLocalidades cliente = clienteQueResponde(destino -> {
            if (destino.contains("name=a&")) {
                return ServidorHttpFalso.json(400, "{\"error\":true,\"reason\":\"Parameter count must be between 1 and 100.\"}");
            }
            if (destino.contains("name=b&")) {
                return ServidorHttpFalso.json(429, "{\"error\":true}");
            }
            return ServidorHttpFalso.json(500, "Internal Server Error");
        });

        assertEquals("El servicio de localidades respondió con un error (HTTP 400).", fallo(() -> cliente.buscar("a")));
        assertTrue(fallo(() -> cliente.buscar("b")).contains("demasiadas consultas"));
        assertEquals("El servicio de localidades respondió con un error (HTTP 500).", fallo(() -> cliente.buscar("c")));
    }

    @Test
    void unaRespuestaQueNoLlegaATiempoEsUnError() throws IOException {
        ClienteLocalidades cliente = clienteQueResponde(destino -> null);

        assertEquals("El servicio de localidades tardó demasiado en responder.", fallo(() -> cliente.buscar("León")));
    }

    @Test
    void unaRespuestaCortadaEsUnError() throws IOException {
        ClienteLocalidades cliente = clienteQueResponde(destino -> ServidorHttpFalso.incompleta("{\"results\":["));

        assertTrue(fallo(() -> cliente.buscar("León")).startsWith("No se pudo completar la consulta"));
    }

    @Test
    void unJsonInvalidoEsUnErrorYNoUnaListaVacia() throws IOException {
        for (String cuerpo : List.of("{\"results\":[{\"name\":", "<html>Error</html>", "", "[]",
                "{\"results\":\"ninguno\"}", "{\"results\":[]} sobrante")) {
            ClienteLocalidades cliente = clienteQueResponde(destino -> ServidorHttpFalso.json(200, cuerpo));
            assertEquals("El servicio de localidades devolvió una respuesta que no se pudo leer.",
                    fallo(() -> cliente.buscar("León")), cuerpo);
            servidor.close();
        }
    }

    @Test
    void sinConexionEsUnError() throws IOException {
        ClienteLocalidades cliente = new ClienteLocalidades(ServidorHttpFalso.sinServidor("/v1/search"),
                Duration.ofSeconds(2), Duration.ofSeconds(2));

        assertTrue(fallo(() -> cliente.buscar("León")).startsWith("No se pudo completar la consulta"));
    }

    // ------------------------------------------------------------------ ayudas

    private ClienteLocalidades clienteQueResponde(Function<String, String> respuestas) throws IOException {
        servidor = new ServidorHttpFalso(respuestas);
        URI uri = servidor.uri("/v1/search");
        return new ClienteLocalidades(uri, Duration.ofSeconds(2), Duration.ofMillis(500));
    }

    private static String fallo(Runnable consulta) {
        return assertThrows(ServicioExternoException.class, consulta::run).getMessage();
    }

    private static String enElCatalogo(String admin1) {
        List<String> coincidencias = CATALOGO.stream()
                .filter(nombre -> ClienteLocalidades.mismoDepartamento(admin1, nombre))
                .toList();
        assertTrue(coincidencias.size() <= 1, "Más de un departamento para " + admin1 + ": " + coincidencias);
        return coincidencias.isEmpty() ? null : coincidencias.get(0);
    }
}
