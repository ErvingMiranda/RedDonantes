package ni.edu.uam.reddonantes.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Cliente de Nager.Date v3 contra un servidor local: sin Internet. Las respuestas copian la forma de las reales
// de /api/v3/PublicHolidays/{año}/NI (consultadas el 30 nov 2026), recortadas a los días que usa cada prueba.
class ClienteFeriadosTest {

    private static final String FERIADOS_2026 = """
            [
             {"date":"2026-09-14","localName":"Batalla de San Jacinto","name":"Battle of San Jacinto",
              "countryCode":"NI","fixed":false,"global":true,"counties":null,"launchYear":null,"types":["Public"]},
             {"date":"2026-09-15","localName":"Día de la Independencia","name":"Independence Day",
              "countryCode":"NI","fixed":false,"global":true,"counties":null,"launchYear":null,"types":["Public"]},
             {"date":"2026-10-12","localName":"Día de la Resistencia Indígena","name":"Indigenous Resistance Day",
              "countryCode":"NI","fixed":false,"global":true,"counties":null,"launchYear":null,"types":["Observance"]},
             {"date":"2026-12-08","localName":"Día de la Purísima Concepción","name":"Immaculate Conception",
              "countryCode":"NI","fixed":false,"global":true,"counties":null,"launchYear":null,"types":["Public"]},
             {"date":"2026-12-25","localName":"Navidad","name":"Christmas Day",
              "countryCode":"NI","fixed":false,"global":true,"counties":null,"launchYear":null,"types":["Public"]}
            ]""";
    private static final String FERIADOS_2027 = """
            [
             {"date":"2027-01-01","localName":"Año Nuevo","name":"New Year's Day","countryCode":"NI",
              "global":true,"counties":null,"types":["Public"]},
             {"date":"2027-02-01","localName":"Día de la Fuerza Aérea","name":"Air Force Day","countryCode":"NI",
              "global":true,"counties":null,"types":["Authorities"]}
            ]""";

    private ServidorHttpFalso servidor;

    @AfterEach
    void cerrar() throws IOException {
        if (servidor != null) {
            servidor.close();
        }
    }

    @Test
    void consultaElAnioDeNicaraguaEnLaVersion3() throws IOException {
        ClienteFeriados cliente = clientePorAnio();

        cliente.feriadosEntre(fecha("2026-12-01"), fecha("2026-12-02"));

        assertEquals(List.of("GET /api/v3/PublicHolidays/2026/NI HTTP/1.1"), servidor.peticiones);
    }

    @Test
    void unFeriadoDentroDelIntervalo() throws IOException {
        List<Feriado> feriados = clientePorAnio().feriadosEntre(fecha("2026-12-07"), fecha("2026-12-09"));

        assertEquals(1, feriados.size());
        Feriado feriado = feriados.get(0);
        assertEquals(fecha("2026-12-08"), feriado.fecha());
        assertEquals("Día de la Purísima Concepción", feriado.nombreLocal());
        assertTrue(feriado.nacional());
        assertTrue(feriado.regiones().isEmpty());
    }

    @Test
    void losExtremosDelIntervaloCuentan() throws IOException {
        ClienteFeriados cliente = clientePorAnio();

        assertEquals(List.of(fecha("2026-12-08")), fechas(cliente.feriadosEntre(fecha("2026-12-08"), fecha("2026-12-20"))));
        assertEquals(List.of(fecha("2026-12-08")), fechas(cliente.feriadosEntre(fecha("2026-12-01"), fecha("2026-12-08"))));
        // Una campaña de un solo día que cae en feriado.
        assertEquals(List.of(fecha("2026-12-25")), fechas(cliente.feriadosEntre(fecha("2026-12-25"), fecha("2026-12-25"))));
    }

    @Test
    void sinCoincidenciasDevuelveUnaListaVacia() throws IOException {
        ClienteFeriados cliente = clientePorAnio();

        assertTrue(cliente.feriadosEntre(fecha("2026-12-09"), fecha("2026-12-24")).isEmpty());
        assertTrue(cliente.feriadosEntre(fecha("2026-12-26"), fecha("2026-12-26")).isEmpty());
    }

    @Test
    void variosFeriadosEnOrdenDeFecha() throws IOException {
        List<Feriado> feriados = clientePorAnio().feriadosEntre(fecha("2026-09-01"), fecha("2026-12-31"));

        assertEquals(List.of(fecha("2026-09-14"), fecha("2026-09-15"), fecha("2026-12-08"), fecha("2026-12-25")),
                fechas(feriados));
    }

    @Test
    void soloAvisaDeLosDiasDeDescanso() throws IOException {
        ClienteFeriados cliente = clientePorAnio();

        assertTrue(cliente.feriadosEntre(fecha("2026-10-12"), fecha("2026-10-12")).isEmpty(), "Observance");
        assertTrue(cliente.feriadosEntre(fecha("2027-02-01"), fecha("2027-02-01")).isEmpty(), "Authorities");
    }

    @Test
    void unIntervaloQueAtraviesaDosAniosConsultaAmbos() throws IOException {
        ClienteFeriados cliente = clientePorAnio();

        List<Feriado> feriados = cliente.feriadosEntre(fecha("2026-12-20"), fecha("2027-01-05"));

        assertEquals(List.of(fecha("2026-12-25"), fecha("2027-01-01")), fechas(feriados));
        assertEquals(List.of("GET /api/v3/PublicHolidays/2026/NI HTTP/1.1", "GET /api/v3/PublicHolidays/2027/NI HTTP/1.1"),
                servidor.peticiones);
    }

    @Test
    void revisionesSimultaneasCompartenLaConsultaDelAnio() throws Exception {
        ClienteFeriados cliente = clientePorAnio();
        LocalDate navidad = fecha("2026-12-25");
        CyclicBarrier inicio = new CyclicBarrier(4);
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<List<Feriado>>> resultados = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                resultados.add(ejecutor.submit(() -> {
                    inicio.await(5, TimeUnit.SECONDS);
                    return cliente.feriadosEntre(navidad, navidad);
                }));
            }
            for (var resultado : resultados) {
                assertEquals(List.of(navidad), fechas(resultado.get(5, TimeUnit.SECONDS)));
            }
        }
        assertEquals(1, servidor.peticiones.size());
    }

    @Test
    void cadaAnioSeConsultaUnaSolaVez() throws IOException {
        ClienteFeriados cliente = clientePorAnio();

        cliente.feriadosEntre(fecha("2026-12-01"), fecha("2026-12-10"));
        cliente.feriadosEntre(fecha("2026-12-05"), fecha("2026-12-31"));
        cliente.feriadosEntre(fecha("2026-09-01"), fecha("2027-01-31"));
        cliente.feriadosEntre(fecha("2027-01-01"), fecha("2027-01-01"));

        assertEquals(2, servidor.peticiones.size(), "2026 y 2027, una vez cada uno: " + servidor.peticiones);
    }

    @Test
    void unAnioQueFalloNoQuedaEnLaCacheYSeReintenta() throws IOException {
        AtomicBoolean caido = new AtomicBoolean(true);
        ClienteFeriados cliente = clienteQueResponde(destino -> caido.get()
                ? ServidorHttpFalso.json(503, "Service Unavailable")
                : ServidorHttpFalso.json(200, FERIADOS_2026));

        assertEquals("El servicio de feriados respondió con un error (HTTP 503).",
                fallo(() -> cliente.feriadosEntre(fecha("2026-12-08"), fecha("2026-12-08"))));
        caido.set(false);

        assertEquals(1, cliente.feriadosEntre(fecha("2026-12-08"), fecha("2026-12-08")).size());
        assertEquals(2, servidor.peticiones.size());
    }

    @Test
    void lasFechasIncompletasOInvertidasNoConsultan() throws IOException {
        ClienteFeriados cliente = clientePorAnio();

        assertThrows(IllegalArgumentException.class, () -> cliente.feriadosEntre(null, fecha("2026-12-08")));
        assertThrows(IllegalArgumentException.class, () -> cliente.feriadosEntre(fecha("2026-12-08"), null));
        assertThrows(IllegalArgumentException.class, () -> cliente.feriadosEntre(fecha("2026-12-09"), fecha("2026-12-08")));
        assertTrue(servidor.peticiones.isEmpty());
    }

    @Test
    void unIntervaloDeMasAniosQueElLimiteNoConsulta() throws IOException {
        ClienteFeriados cliente = clientePorAnio();

        // Tres años naturales es el máximo: 2026, 2027 y 2028.
        cliente.feriadosEntre(fecha("2026-12-31"), fecha("2028-01-01"));
        assertThrows(IllegalArgumentException.class, () -> cliente.feriadosEntre(fecha("2026-12-31"), fecha("2029-01-01")));
        assertThrows(IllegalArgumentException.class, () -> cliente.feriadosEntre(fecha("2026-01-01"), fecha("2999-01-01")));
        assertEquals(3, servidor.peticiones.size());
    }

    @Test
    void unFeriadoRegionalConservaSusRegiones() throws IOException {
        String cuerpo = """
                [
                 {"date":"2026-12-10","localName":"Feriado regional de prueba","name":"Regional test",
                  "global":false,"counties":["NI-AN","NI-AS"],"types":["Public"]},
                 {"date":"2026-12-11","localName":"Regional sin regiones","global":false,"counties":null},
                 {"date":"2026-12-12","localName":"Sin global pero con regiones","counties":["NI-LE"]},
                 {"date":"2026-12-13","localName":"Sin global ni regiones"}
                ]""";
        List<Feriado> feriados = clienteQueResponde(destino -> ServidorHttpFalso.json(200, cuerpo))
                .feriadosEntre(fecha("2026-12-01"), fecha("2026-12-31"));

        assertEquals(new Feriado(fecha("2026-12-10"), "Feriado regional de prueba", false, List.of("NI-AN", "NI-AS")),
                feriados.get(0));
        assertEquals(new Feriado(fecha("2026-12-11"), "Regional sin regiones", false, List.of()), feriados.get(1));
        assertFalse(feriados.get(2).nacional());
        assertTrue(feriados.get(3).nacional());
    }

    @Test
    void sinLocalNameUsaElNombreDelServicioSinTraducirlo() throws IOException {
        String cuerpo = "[{\"date\":\"2026-12-08\",\"name\":\"Immaculate Conception\",\"global\":true}]";

        Feriado feriado = clienteQueResponde(destino -> ServidorHttpFalso.json(200, cuerpo))
                .feriadosEntre(fecha("2026-12-08"), fecha("2026-12-08")).get(0);

        assertEquals("Immaculate Conception", feriado.nombreLocal());
    }

    @Test
    void unErrorHttpEsUnErrorConMensaje() throws IOException {
        ClienteFeriados cliente = clienteQueResponde(destino -> destino.contains("/2026/")
                ? ServidorHttpFalso.json(404, "")
                : ServidorHttpFalso.json(429, "{}"));

        assertEquals("El servicio de feriados respondió con un error (HTTP 404).",
                fallo(() -> cliente.feriadosEntre(fecha("2026-12-08"), fecha("2026-12-08"))));
        assertTrue(fallo(() -> cliente.feriadosEntre(fecha("2027-01-01"), fecha("2027-01-01")))
                .contains("demasiadas consultas"));
    }

    @Test
    void unaFallaEnUnoDeLosAniosNoDaUnaRespuestaParcial() throws IOException {
        ClienteFeriados cliente = clienteQueResponde(destino -> destino.contains("/2026/")
                ? ServidorHttpFalso.json(200, FERIADOS_2026)
                : ServidorHttpFalso.json(500, ""));

        assertThrows(ServicioExternoException.class,
                () -> cliente.feriadosEntre(fecha("2026-12-20"), fecha("2027-01-05")));
    }

    @Test
    void sinConexionEsUnErrorYNoUnaListaVacia() throws IOException {
        ClienteFeriados cliente = new ClienteFeriados(ServidorHttpFalso.sinServidor("/api/v3/PublicHolidays/"),
                Duration.ofSeconds(2), Duration.ofSeconds(2));

        assertTrue(fallo(() -> cliente.feriadosEntre(fecha("2026-12-08"), fecha("2026-12-08")))
                .startsWith("No se pudo completar la consulta al servicio de feriados"));
    }

    @Test
    void unaRespuestaQueNoLlegaATiempoEsUnError() throws IOException {
        ClienteFeriados cliente = clienteQueResponde(destino -> null);

        assertEquals("El servicio de feriados tardó demasiado en responder.",
                fallo(() -> cliente.feriadosEntre(fecha("2026-12-08"), fecha("2026-12-08"))));
    }

    @Test
    void unaRespuestaIlegibleEsUnError() throws IOException {
        for (String cuerpo : List.of("{\"date\":\"2026-12-08\"}", "[{\"date\":\"08/12/2026\",\"localName\":\"X\"}]",
                "[{\"localName\":\"Sin fecha\"}]", "[{\"date\":", "no es JSON")) {
            ClienteFeriados cliente = clienteQueResponde(destino -> ServidorHttpFalso.json(200, cuerpo));
            assertEquals("El servicio de feriados devolvió una respuesta que no se pudo leer.",
                    fallo(() -> cliente.feriadosEntre(fecha("2026-12-08"), fecha("2026-12-08"))), cuerpo);
            servidor.close();
        }
    }

    // ------------------------------------------------------------------ ayudas

    private ClienteFeriados clientePorAnio() throws IOException {
        return clienteQueResponde(destino -> {
            if (destino.equals("/api/v3/PublicHolidays/2026/NI")) {
                return ServidorHttpFalso.json(200, FERIADOS_2026);
            }
            if (destino.equals("/api/v3/PublicHolidays/2027/NI")) {
                return ServidorHttpFalso.json(200, FERIADOS_2027);
            }
            return ServidorHttpFalso.json(200, "[]");
        });
    }

    private ClienteFeriados clienteQueResponde(Function<String, String> respuestas) throws IOException {
        servidor = new ServidorHttpFalso(respuestas);
        return new ClienteFeriados(servidor.uri("/api/v3/PublicHolidays/"), Duration.ofSeconds(2), Duration.ofMillis(500));
    }

    private static String fallo(Runnable consulta) {
        return assertThrows(ServicioExternoException.class, consulta::run).getMessage();
    }

    private static List<LocalDate> fechas(List<Feriado> feriados) {
        return feriados.stream().map(Feriado::fecha).toList();
    }

    private static LocalDate fecha(String texto) {
        return LocalDate.parse(texto);
    }
}
