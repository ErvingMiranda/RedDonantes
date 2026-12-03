package ni.edu.uam.reddonantes.service;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.HospitalDAO;
import ni.edu.uam.reddonantes.dao.JPAUtil;
import ni.edu.uam.reddonantes.dao.SolicitudDAO;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.UnidadAsignada;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;
import ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.Estado;
import ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.Saldo;
import ni.edu.uam.reddonantes.service.SolicitudService.ResultadoAsignacion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static ni.edu.uam.reddonantes.model.Componente.GLOBULOS_ROJOS;
import static ni.edu.uam.reddonantes.model.Componente.PLASMA;
import static ni.edu.uam.reddonantes.model.FactorRh.NEGATIVO;
import static ni.edu.uam.reddonantes.model.GrupoAbo.O;
import static ni.edu.uam.reddonantes.model.PrioridadSolicitud.NORMAL;
import static ni.edu.uam.reddonantes.model.PrioridadSolicitud.URGENTE;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.abrir;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.bloquear;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.crearUnidad;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.esperarBloqueadas;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.estado;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.hoy;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.registrar;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.saldo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// S2, S3 y S4 (plan v7, sección 05) con el servicio real: dos hilos, cada uno con su propio EntityManager,
// salen a la vez (CountDownLatch) y una tercera sesión retiene el bloqueo hasta que PostgreSQL muestra a los dos
// esperando. Después se coteja el estado final en la base.
class SolicitudesConcurrenciaIT {

    private final SolicitudService servicio = new SolicitudService();
    private final InventarioService inventario = new InventarioService();

    @BeforeAll
    static void verificarBaseDesechable() {
        assumeTrue(DatosPruebaSolicitudes.baseDesechable(),
                "F2 requiere BD_URL y BD_PRUEBA_URL hacia la misma base local desechable.");
        new SolicitudService().listar();
    }

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    @Test
    void desconectarLaAsignacionNoRevierteUnaEscrituraSanaDelMismoPool() throws Exception {
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 1, URGENTE);
        long unidad = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy().plusDays(9));
        try (ExecutorService operador = Executors.newSingleThreadExecutor();
             Connection bloqueo = abrir(); Connection observador = abrir();
             EntityManager sana = JPAUtil.crearEntityManager()) {
            String nombre = "Hospital de prueba " + solicitud;
            long hospital;
            try (var consulta = observador.prepareStatement("""
                    INSERT INTO hospital (nombre, departamento_id) VALUES (?, 1) RETURNING id
                    """)) {
                consulta.setString(1, nombre);
                try (var fila = consulta.executeQuery()) {
                    assertTrue(fila.next());
                    hospital = fila.getLong(1);
                }
            }
            bloquear(bloqueo, "solicitud", solicitud);
            int pidBloqueo;
            try (var consulta = bloqueo.createStatement();
                 var fila = consulta.executeQuery("SELECT pg_backend_pid()")) {
                assertTrue(fila.next());
                pidBloqueo = fila.getInt(1);
            }
            sana.getTransaction().begin();
            assertEquals(1, sana.createNativeQuery("""
                    UPDATE banco_sangre.hospital SET nombre = ?1 WHERE id = ?2
                    """).setParameter(1, nombre + " actualizado").setParameter(2, hospital).executeUpdate());

            Future<ServicioException> intento = operador.submit(() -> assertThrows(ServicioException.class,
                    () -> servicio.asignar(solicitud, List.of(unidad))));
            esperarBloqueadas(observador, "solicitud", 1);
            int pidSano = ((Number) sana.createNativeQuery("SELECT pg_backend_pid()").getSingleResult()).intValue();
            try (var consulta = observador.prepareStatement("""
                    SELECT pid FROM pg_stat_activity
                    WHERE datname = current_database() AND usename = current_user
                      AND ? = ANY(pg_blocking_pids(pid))
                    """)) {
                consulta.setInt(1, pidBloqueo);
                int pidAsignacion;
                try (var fila = consulta.executeQuery()) {
                    assertTrue(fila.next());
                    pidAsignacion = fila.getInt(1);
                    assertNotEquals(pidSano, pidAsignacion);
                    assertFalse(fila.next(), "Solo la asignación debe estar esperando ese bloqueo");
                }
                try (var terminar = observador.prepareStatement("SELECT pg_terminate_backend(?)")) {
                    terminar.setInt(1, pidAsignacion);
                    try (var fila = terminar.executeQuery()) {
                        assertTrue(fila.next() && fila.getBoolean(1));
                    }
                }
            }

            ServicioException error = intento.get(10, TimeUnit.SECONDS);
            assertTrue(error.isSinConexion());
            assertTrue(error.getMessage().contains("No hay conexión"));
            assertEquals("DISPONIBLE", estado(observador, unidad).destino());
            assertEquals(new Saldo(0, 1, "PENDIENTE"), saldo(observador, solicitud));
            sana.getTransaction().commit();
            assertEquals(1, contar(observador,
                    "SELECT count(*) FROM hospital WHERE id = ? AND nombre LIKE '% actualizado'", hospital));

            bloqueo.rollback();
            assertEquals(new ResultadoAsignacion(solicitud, 1, 0), servicio.asignar(solicitud, List.of(unidad)));
            assertEquals(solicitud, estado(observador, unidad).solicitudId());
            assertEquals(new Saldo(1, 0, "COMPLETA"), saldo(observador, solicitud));
        }
    }

    @Test
    void revalidaElVencimientoDeTodoElLoteSiElBloqueoCruzaMedianoche() throws Exception {
        LocalDate hoy = hoy();
        Instant medianoche = hoy.plusDays(1).atStartOfDay(SolicitudService.ZONA).toInstant();
        var instante = new AtomicReference<>(medianoche.minusSeconds(1));
        InstantSource tiempo = instante::get;
        Clock reloj = tiempo.withZone(SolicitudService.ZONA);
        var conReloj = new SolicitudService(new SolicitudDAO(), new HospitalDAO(), inventario, new DonanteDAO(), reloj);
        long solicitud = registrar(conReloj, GLOBULOS_ROJOS, O, NEGATIVO, 2, URGENTE);
        long vigente = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(1));
        long venceHoy = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy);

        try (ExecutorService operador = Executors.newSingleThreadExecutor();
             Connection bloqueo = abrir(); Connection observador = abrir()) {
            bloquear(bloqueo, "unidad_sanguinea", venceHoy);
            var intento = operador.submit(() -> assertThrows(ConflictoException.class,
                    () -> conReloj.asignar(solicitud, List.of(vigente, venceHoy))));
            esperarBloqueadas(observador, "unidad_sanguinea", 1);
            instante.set(medianoche);
            bloqueo.rollback();
            assertTrue(intento.get(10, TimeUnit.SECONDS).getMessage().contains("venció"));
            assertEquals("DISPONIBLE", estado(observador, venceHoy).destino());
            assertEquals("DISPONIBLE", estado(observador, vigente).destino());
            assertEquals(new Saldo(0, 2, "PENDIENTE"), saldo(observador, solicitud));

            assertEquals(new ResultadoAsignacion(solicitud, 1, 1), conReloj.asignar(solicitud, List.of(vigente)));
            assertEquals(medianoche, estado(observador, vigente).fechaAsignacion().toInstant());
        }
    }

    @Test
    void detalleMuestraSaldoEHistorialCoherentesAntesYDespuesDeConfirmar() throws Exception {
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 2, URGENTE);
        long primera = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy().plusDays(9));
        long segunda = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy().plusDays(10));
        servicio.asignar(solicitud, List.of(primera));

        try (EntityManager concurrente = JPAUtil.crearEntityManager()) {
            concurrente.getTransaction().begin();
            assertEquals(1, concurrente.createNativeQuery("""
                    UPDATE banco_sangre.unidad_sanguinea
                       SET destino = 'ASIGNADA', solicitud_id = ?1, fecha_asignacion = now()
                     WHERE id = ?2
                    """).setParameter(1, solicitud).setParameter(2, segunda).executeUpdate());
            comprobarDetalle(solicitud, 1, List.of(primera));
            concurrente.getTransaction().commit();
        }
        comprobarDetalle(solicitud, 0, List.of(primera, segunda));
    }

    private void comprobarDetalle(long id, int saldo, List<Long> asignadas) {
        var detalle = servicio.consultarDetalle(id);
        assertEquals(saldo, detalle.solicitud().saldo());
        assertEquals(asignadas.size(), detalle.solicitud().asignadas());
        assertEquals(asignadas, detalle.asignadas().stream().map(UnidadAsignada::id).toList());
    }

    @Test
    void s2DosSolicitudesConfirmanLaMismaUnidadYSoloUnaLaRecibe() throws Exception {
        long primera = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 1, URGENTE);
        long segunda = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 1, NORMAL);
        long unidad = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy().plusDays(10));

        List<Resultado> resultados;
        try (Connection bloqueo = abrir(); Connection observador = abrir()) {
            bloquear(bloqueo, "unidad_sanguinea", unidad);
            resultados = aLaVez(observador, bloqueo, "unidad_sanguinea",
                    () -> servicio.asignar(primera, List.of(unidad)),
                    () -> servicio.asignar(segunda, List.of(unidad)));
        }

        Resultado ganador = unicoConfirmado(resultados);
        Resultado perdedor = resultados.get(1 - resultados.indexOf(ganador));
        assertMensaje(perdedor, "ya fue asignada a otra solicitud", "No se asignó ninguna unidad");
        long solicitudGanadora = ganador == resultados.get(0) ? primera : segunda;
        long solicitudPerdedora = solicitudGanadora == primera ? segunda : primera;
        try (Connection sesion = abrir()) {
            Estado final_ = estado(sesion, unidad);
            assertEquals("ASIGNADA", final_.destino());
            assertEquals(solicitudGanadora, final_.solicitudId());
            assertNotNull(final_.fechaAsignacion());
            assertEquals(new Saldo(1, 0, "COMPLETA"), saldo(sesion, solicitudGanadora));
            assertEquals(new Saldo(0, 1, "PENDIENTE"), saldo(sesion, solicitudPerdedora));
            assertEquals(1, contar(sesion, "SELECT count(*) FROM unidad_sanguinea WHERE id = ? AND solicitud_id IS NOT NULL", unidad));
        }
    }

    @Test
    void s3SiLaAsignacionLlegaPrimeroElDescarteInformaQueYaEstaAsignada() throws Exception {
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 1, URGENTE);
        long unidad = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy().plusDays(10));

        List<Resultado> resultados;
        try (Connection bloqueo = abrir(); Connection observador = abrir()) {
            bloquear(bloqueo, "unidad_sanguinea", unidad);
            resultados = enOrden(observador, bloqueo, "unidad_sanguinea",
                    () -> servicio.asignar(solicitud, List.of(unidad)),
                    () -> {
                        inventario.descartar(unidad, "Descarte simultáneo F2");
                        return null;
                    });
        }

        assertNull(resultados.get(0).error());
        assertMensaje(resultados.get(1), "ya está asignada");
        try (Connection sesion = abrir()) {
            Estado final_ = estado(sesion, unidad);
            assertEquals("ASIGNADA", final_.destino());
            assertEquals(solicitud, final_.solicitudId());
            assertNull(final_.fechaDescarte());
            assertNull(final_.motivo());
            assertEquals(new Saldo(1, 0, "COMPLETA"), saldo(sesion, solicitud));
        }
    }

    @Test
    void s3SiElDescarteLlegaPrimeroLaAsignacionRevierteYExplicaElConflicto() throws Exception {
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 2, URGENTE);
        long descartada = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy().plusDays(10));
        long otra = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy().plusDays(11));

        List<Resultado> resultados;
        try (Connection bloqueo = abrir(); Connection observador = abrir()) {
            bloquear(bloqueo, "unidad_sanguinea", descartada);
            resultados = enOrden(observador, bloqueo, "unidad_sanguinea",
                    () -> {
                        inventario.descartar(descartada, "Inventario confirma primero");
                        return null;
                    },
                    () -> servicio.asignar(solicitud, List.of(descartada, otra)));
        }

        assertNull(resultados.get(0).error());
        assertMensaje(resultados.get(1), SolicitudService.codigoUnidad(descartada) + " fue descartada",
                "No se asignó ninguna unidad");
        try (Connection sesion = abrir()) {
            Estado final_ = estado(sesion, descartada);
            assertEquals("DESCARTADA", final_.destino());
            assertEquals("Inventario confirma primero", final_.motivo());
            assertNull(final_.solicitudId());
            assertNull(final_.fechaAsignacion());
            // La otra unidad de la misma confirmación tampoco se asignó: la operación es atómica.
            assertEquals("DISPONIBLE", estado(sesion, otra).destino());
            assertEquals(new Saldo(0, 2, "PENDIENTE"), saldo(sesion, solicitud));
        }
    }

    @Test
    void s4DosOperadoresConUnidadesDistintasNoSuperanElUltimoCupo() throws Exception {
        LocalDate hoy = hoy();
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 3, URGENTE);
        servicio.asignar(solicitud, List.of(crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(5)),
                crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(6))));
        long u3 = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(7));
        long u4 = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(8));

        List<Resultado> resultados;
        try (Connection bloqueo = abrir(); Connection observador = abrir()) {
            assertEquals(new Saldo(2, 1, "PARCIAL"), saldo(observador, solicitud));
            // Ninguna unidad choca con la otra: solo el bloqueo de la solicitud los pone en fila.
            bloquear(bloqueo, "solicitud", solicitud);
            resultados = aLaVez(observador, bloqueo, "solicitud",
                    () -> servicio.asignar(solicitud, List.of(u3)),
                    () -> servicio.asignar(solicitud, List.of(u4)));
        }

        Resultado ganador = unicoConfirmado(resultados);
        assertEquals(new ResultadoAsignacion(solicitud, 1, 0), ganador.valor());
        Resultado perdedor = resultados.get(1 - resultados.indexOf(ganador));
        assertMensaje(perdedor, "ya está completa", "No se asignó ninguna unidad");
        long unidadPerdedora = ganador == resultados.get(0) ? u4 : u3;
        try (Connection sesion = abrir()) {
            assertEquals(new Saldo(3, 0, "COMPLETA"), saldo(sesion, solicitud));
            assertEquals(3, contar(sesion, "SELECT count(*) FROM unidad_sanguinea WHERE solicitud_id = ? AND destino = 'ASIGNADA'", solicitud));
            assertEquals("DISPONIBLE", estado(sesion, unidadPerdedora).destino());
        }
    }

    @Test
    void lasBarrerasDeLaBaseSeTraducenAMensajesYRevierten() throws Exception {
        LocalDate hoy = hoy();
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 1, URGENTE);
        long disponible = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(9));
        long descartada = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(9));
        inventario.descartar(descartada, "Barrera F2");
        long plasma = crearUnidad(PLASMA, O, NEGATIVO, hoy.plusDays(9));

        try (Connection sesion = abrir()) {
            Saldo antes = saldo(sesion, solicitud);
            // Se salta la revalidación del servicio para llegar a las barreras de V001 y V004.
            assertBarrera(solicitud, descartada, this::asignarSinRevisar, "23514", "asignó o descartó");
            assertBarrera(solicitud, plasma, this::asignarSinRevisar, "23503", "no es del componente");
            assertBarrera(solicitud, disponible, unidad -> {
                asignarSinRevisar(unidad);
                unidad.setFechaAsignacion(null);
            }, "23514", "datos incoherentes");
            assertEquals(antes, saldo(sesion, solicitud));
            assertEquals("DISPONIBLE", estado(sesion, disponible).destino());

            servicio.asignar(solicitud, List.of(disponible));
            long sobrante = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(9));
            assertBarrera(solicitud, sobrante, this::asignarSinRevisar, "23514", "ya no tiene saldo");
            assertEquals(new Saldo(1, 0, "COMPLETA"), saldo(sesion, solicitud));
            assertEquals("DISPONIBLE", estado(sesion, sobrante).destino());
        }
    }

    @Test
    void s4UnBloqueoQueSuperaElTiempoDeEsperaDeLaCuentaSeInformaSinAsignar() throws Exception {
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 1, URGENTE);
        long unidad = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy().plusDays(9));
        try (Connection bloqueo = abrir()) {
            bloquear(bloqueo, "solicitud", solicitud);
            long inicio = System.nanoTime();
            ConflictoException espera = assertThrows(ConflictoException.class,
                    () -> servicio.asignar(solicitud, List.of(unidad)));
            assertTrue(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - inicio) >= 4);
            assertTrue(espera.getMessage().contains("Otro operador está asignando"), espera.getMessage());
            bloqueo.rollback();
        }
        try (Connection sesion = abrir()) {
            assertEquals("DISPONIBLE", estado(sesion, unidad).destino());
            assertEquals(new Saldo(0, 1, "PENDIENTE"), saldo(sesion, solicitud));
        }
    }

    private void asignarSinRevisar(UnidadSanguinea unidad) {
        unidad.setDestino(DestinoUnidad.ASIGNADA);
        unidad.setFechaAsignacion(OffsetDateTime.now(ZoneOffset.UTC));
    }

    private static void assertBarrera(long solicitud, long unidad, Consumer<UnidadSanguinea> cambio, String sqlState,
                                      String mensaje) {
        RuntimeException fallo = assertThrows(RuntimeException.class, () -> new SolicitudDAO().asignarConBloqueo(
                solicitud, List.of(unidad), (bloqueada, saldo, unidades) -> {
                    UnidadSanguinea fila = unidades.get(unidad);
                    fila.setSolicitudId(bloqueada.getId());
                    cambio.accept(fila);
                    return null;
                }));
        assertEquals(sqlState, ErrorBaseDatos.sqlState(fallo));
        RuntimeException traducido = SolicitudService.traducirAsignacion(fallo);
        assertInstanceOf(ConflictoException.class, traducido);
        assertTrue(traducido.getMessage().contains(mensaje), traducido.getMessage());
        assertTrue(traducido.getMessage().contains("No se asignó ninguna unidad"));
    }

    // Los dos salen a la vez; el bloqueo de la tercera sesión se suelta cuando PostgreSQL muestra a ambos esperando.
    private static List<Resultado> aLaVez(Connection observador, Connection bloqueo, String tabla,
                                          Callable<?> primero, Callable<?> segundo) throws Exception {
        CountDownLatch salida = new CountDownLatch(1);
        try (ExecutorService operadores = Executors.newFixedThreadPool(2)) {
            List<Future<?>> intentos = new ArrayList<>();
            for (Callable<?> operacion : List.of(primero, segundo)) {
                intentos.add(operadores.submit(() -> {
                    salida.await();
                    return operacion.call();
                }));
            }
            salida.countDown();
            esperarBloqueadas(observador, tabla, 2);
            bloqueo.commit();
            return recoger(intentos);
        }
    }

    // El primero entra en la fila de espera antes que el segundo; PostgreSQL respeta ese orden al soltar la fila.
    private static List<Resultado> enOrden(Connection observador, Connection bloqueo, String tabla,
                                           Callable<?> primero, Callable<?> segundo) throws Exception {
        try (ExecutorService operadores = Executors.newFixedThreadPool(2)) {
            List<Future<?>> intentos = new ArrayList<>();
            intentos.add(operadores.submit(primero));
            esperarBloqueadas(observador, tabla, 1);
            intentos.add(operadores.submit(segundo));
            esperarBloqueadas(observador, tabla, 2);
            bloqueo.commit();
            return recoger(intentos);
        }
    }

    private static List<Resultado> recoger(List<Future<?>> intentos) throws Exception {
        List<Resultado> resultados = new ArrayList<>();
        for (Future<?> intento : intentos) {
            try {
                resultados.add(new Resultado(intento.get(10, TimeUnit.SECONDS), null));
            } catch (ExecutionException e) {
                resultados.add(new Resultado(null, e.getCause()));
            }
        }
        return resultados;
    }

    private static Resultado unicoConfirmado(List<Resultado> resultados) {
        List<Resultado> confirmados = resultados.stream().filter(resultado -> resultado.error() == null).toList();
        assertEquals(1, confirmados.size(), "Solo una operación debe confirmarse: " + resultados);
        return confirmados.getFirst();
    }

    private static void assertMensaje(Resultado resultado, String... fragmentos) {
        ConflictoException conflicto = assertInstanceOf(ConflictoException.class, resultado.error());
        for (String fragmento : fragmentos) {
            assertTrue(conflicto.getMessage().contains(fragmento), conflicto.getMessage());
        }
    }

    private static int contar(Connection sesion, String sql, long id) throws SQLException {
        try (var consulta = sesion.prepareStatement(sql)) {
            consulta.setLong(1, id);
            try (var fila = consulta.executeQuery()) {
                fila.next();
                return fila.getInt(1);
            }
        }
    }

    private record Resultado(Object valor, Throwable error) {
    }
}
