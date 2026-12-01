package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.JPAUtil;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.service.InventarioService.Caducidad;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class InventarioT04T07IT {

    private static final String BD_URL = System.getenv("BD_URL");
    private final InventarioService inventario = new InventarioService();

    @BeforeAll
    static void verificarBaseDesechable() {
        assumeTrue(BaseDesechable.permiteEscrituras(BD_URL, System.getenv("BD_PRUEBA_URL")),
                "F1 requiere BD_URL y BD_PRUEBA_URL hacia la misma base local desechable.");
        // La validación del esquema se hace antes de medir esperas de bloqueo.
        new InventarioService().listar();
    }

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    @Test
    void t07LeeUnidadesRealesYOrdenaLasExistenciasPorVencimientoEId() throws SQLException {
        LocalDate hoy = LocalDate.now();
        long futura = crearUnidad(hoy.plusDays(8));
        long hoy1 = crearUnidad(hoy);
        long hoy2 = crearUnidad(hoy);
        long vencida = crearUnidad(hoy.minusDays(1));
        long descartada = crearUnidad(hoy);
        inventario.descartar(descartada, "Prueba de exclusión");
        long asignada = crearUnidad(hoy);
        long solicitud = crearSolicitud();
        try (Connection sesion = abrir()) {
            asignar(sesion, asignada, solicitud);
        }

        List<Unidad> listado = inventario.listar();
        assertTrue(listado.stream().anyMatch(fila -> fila.datos().id() == futura));
        Unidad venceHoy = unidadEn(listado, hoy1);
        assertEquals(Caducidad.POR_VENCER, venceHoy.caducidad());
        assertEquals(0, venceHoy.diasRestantes());
        Unidad yaVencio = unidadEn(listado, vencida);
        assertEquals(Caducidad.VENCIDA, yaVencio.caducidad());
        assertEquals(DestinoUnidad.DISPONIBLE, yaVencio.datos().destino());

        var idsDelCaso = List.of(futura, hoy1, hoy2, vencida, descartada, asignada);
        List<Long> elegibles = inventario.listarElegibles(Componente.PLASMA, hoy).stream()
                .map(fila -> fila.datos().id())
                .filter(idsDelCaso::contains)
                .toList();

        assertEquals(List.of(hoy1, hoy2, futura), elegibles);
        assertTrue(inventario.listarElegibles(Componente.GLOBULOS_ROJOS, hoy).stream()
                .noneMatch(fila -> idsDelCaso.contains(fila.datos().id())));
    }

    @Test
    void t04DescartaUnaDisponibleVigenteYUnaVencidaSinCambiarOrigenNiSaldos() throws SQLException {
        for (int dias : List.of(8, -1)) {
            long id = crearUnidad(LocalDate.now().plusDays(dias));
            try (Connection sesion = abrir()) {
                String origen = origen(sesion, id);
                String saldos = saldos(sesion);
                OffsetDateTime antes = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(1);
                inventario.descartar(id, "  Bolsa dañada  ");
                Estado estado = estado(sesion, id);
                assertEquals(new Estado("DESCARTADA", "Bolsa dañada", estado.fechaDescarte(), null, null), estado);
                assertTrue(estado.fechaDescarte().isAfter(antes));
                assertTrue(estado.fechaDescarte().isBefore(OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(1)));
                assertEquals(origen, origen(sesion, id));
                assertEquals(saldos, saldos(sesion));
            }
        }
    }

    @Test
    void t04RechazaAsignadasDescartadasYUnidadesQueYaNoExisten() throws SQLException {
        long idAsignada = crearUnidad(LocalDate.now());
        long idDescartada = crearUnidad(LocalDate.now());
        long solicitud = crearSolicitud();
        try (Connection sesion = abrir()) {
            asignar(sesion, idAsignada, solicitud);
            inventario.descartar(idDescartada, "Primer motivo");
            Estado asignada = estado(sesion, idAsignada);
            Estado descartada = estado(sesion, idDescartada);

            assertTrue(assertThrows(ConflictoException.class, () -> inventario.descartar(idAsignada, "Otro motivo"))
                    .getMessage().contains("asignada"));
            assertTrue(assertThrows(ConflictoException.class, () -> inventario.descartar(idDescartada, "Segundo motivo"))
                    .getMessage().contains("descartada"));
            assertThrows(ConflictoException.class, () -> inventario.descartar(Long.MAX_VALUE, "Motivo"));
            assertEquals(asignada, estado(sesion, idAsignada));
            assertEquals(descartada, estado(sesion, idDescartada));
        }
    }

    @Test
    void s3DosDescartesEnEsperaSoloConfirmanUnMotivo() throws Exception {
        long id = crearUnidad(LocalDate.now());
        try (ExecutorService operadores = Executors.newFixedThreadPool(2);
             Connection bloqueo = abrir(); Connection observador = abrir()) {
            fijarBloqueo(bloqueo, id);
            Future<?> primero = operadores.submit(() -> inventario.descartar(id, "Motivo A"));
            Future<?> segundo = operadores.submit(() -> inventario.descartar(id, "Motivo B"));

            esperarEnPostgres(observador, "select", 2);
            bloqueo.commit();

            int confirmados = 0;
            for (Future<?> intento : List.of(primero, segundo)) {
                try {
                    intento.get(10, TimeUnit.SECONDS);
                    confirmados++;
                } catch (ExecutionException e) {
                    assertInstanceOf(ConflictoException.class, e.getCause());
                    assertTrue(e.getCause().getMessage().contains("ya está descartada"));
                }
            }
            assertEquals(1, confirmados);
            Estado estado = estado(observador, id);
            assertEquals("DESCARTADA", estado.destino());
            assertTrue(List.of("Motivo A", "Motivo B").contains(estado.motivo()));
        }
    }

    @Test
    void s3SiLaAsignacionConfirmaTrasSeleccionElDescarteLeeElNuevoDestino() throws Exception {
        long id = crearUnidad(LocalDate.now());
        long solicitud = crearSolicitud();
        assertEquals(DestinoUnidad.DISPONIBLE, unidadEn(inventario.listar(), id).datos().destino());

        try (ExecutorService operador = Executors.newSingleThreadExecutor();
             Connection asignador = abrir(); Connection observador = abrir()) {
            asignador.setAutoCommit(false);
            asignar(asignador, id, solicitud);
            Future<?> intento = operador.submit(() -> inventario.descartar(id, "Descarte tardío"));
            esperarEnPostgres(observador, "select", 1);
            asignador.commit();

            ExecutionException fallo = assertThrows(ExecutionException.class, () -> intento.get(10, TimeUnit.SECONDS));
            assertInstanceOf(ConflictoException.class, fallo.getCause());
            assertTrue(fallo.getCause().getMessage().contains("ya está asignada"));
            Estado estado = estado(observador, id);
            assertEquals("ASIGNADA", estado.destino());
            assertEquals(solicitud, estado.solicitudId());
            assertNotNull(estado.fechaAsignacion());
            assertNull(estado.fechaDescarte());
            assertNull(estado.motivo());
        }
    }

    @Test
    void s3SiElDescarteEntraPrimeroLaAsignacionSeRevierteYNoConsumeSaldo() throws Exception {
        long id = crearUnidad(LocalDate.now());
        long solicitud = crearSolicitud();
        try (ExecutorService operadores = Executors.newFixedThreadPool(2);
             Connection bloqueo = abrir(); Connection observador = abrir()) {
            String saldos = saldos(observador);
            fijarBloqueo(bloqueo, id);
            Future<?> descarte = operadores.submit(() -> inventario.descartar(id, "F1 confirma primero"));
            esperarEnPostgres(observador, "select", 1);
            Future<?> asignacion = operadores.submit(() -> {
                try (Connection asignador = abrir()) {
                    asignar(asignador, id, solicitud);
                }
                return null;
            });
            esperarEnPostgres(observador, "update", 1);
            bloqueo.commit();

            descarte.get(10, TimeUnit.SECONDS);
            ExecutionException fallo = assertThrows(ExecutionException.class, () -> asignacion.get(10, TimeUnit.SECONDS));
            assertEquals("23514", assertInstanceOf(SQLException.class, fallo.getCause()).getSQLState());
            Estado estado = estado(observador, id);
            assertEquals("DESCARTADA", estado.destino());
            assertEquals("F1 confirma primero", estado.motivo());
            assertNull(estado.solicitudId());
            assertEquals(saldos, saldos(observador));
        }
    }

    @Test
    void t04RevierteSiPostgresqlRechazaUnDescarteYProtegeElDestinoTerminal() throws SQLException {
        long id = crearUnidad(LocalDate.now());
        try (Connection sesion = abrir()) {
            Estado antes = estado(sesion, id);
            RuntimeException fallo = assertThrows(RuntimeException.class,
                    () -> new UnidadSanguineaDAO().descartarConBloqueo(id, unidad -> {
                        unidad.setDestino(DestinoUnidad.DESCARTADA);
                        unidad.setFechaDescarte(OffsetDateTime.now(ZoneOffset.UTC));
                        unidad.setMotivoDescarte("   ");
                    }));
            assertEquals("23514", ErrorBaseDatos.sqlState(fallo));
            assertEquals("ck_unidad_destino_coherente", ErrorBaseDatos.restriccion(fallo));
            assertEquals(antes, estado(sesion, id));

            inventario.descartar(id, "Motivo persistido");
            Estado despues = estado(sesion, id);
            SQLException terminal = assertThrows(SQLException.class, () -> ejecutar(sesion,
                    "UPDATE unidad_sanguinea SET motivo_descarte = 'Otro motivo' WHERE id = ?", id));
            assertEquals("23514", terminal.getSQLState());
            assertTrue(terminal.getMessage().contains("destino terminal"));
            assertEquals(despues, estado(sesion, id));
        }
    }

    private static Unidad unidadEn(List<Unidad> listado, long id) {
        return listado.stream().filter(fila -> fila.datos().id() == id).findFirst().orElseThrow();
    }

    private static Connection abrir() throws SQLException {
        return DriverManager.getConnection(BD_URL, System.getenv("BD_USER"), System.getenv("BD_PASSWORD"));
    }

    private static long crearUnidad(LocalDate vencimiento) throws SQLException {
        // Usa un día libre de un donante de S001 para poder repetir la suite en la misma base.
        try (Connection sesion = abrir(); PreparedStatement consulta = preparar(sesion, """
                WITH donante_prueba AS (
                    SELECT id FROM donante WHERE cedula = '001-150390-0001A'
                ), nueva AS (
                    INSERT INTO donacion (donante_id, fecha_donacion, observaciones)
                    SELECT d.id, current_date - dias, 'Prueba local F1'
                    FROM donante_prueba d CROSS JOIN generate_series(1, 3650) dias
                    WHERE NOT EXISTS (SELECT 1 FROM donacion n
                                      WHERE n.donante_id = d.id AND n.fecha_donacion = current_date - dias)
                    ORDER BY dias LIMIT 1
                    RETURNING id
                )
                INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento)
                SELECT id, 'PLASMA', 'O', 'NEGATIVO', ? FROM nueva RETURNING id
                """, vencimiento); var resultado = consulta.executeQuery()) {
            assertTrue(resultado.next(), "Se requieren los datos de S001");
            return resultado.getLong(1);
        }
    }

    private static long crearSolicitud() throws SQLException {
        try (Connection sesion = abrir(); PreparedStatement consulta = preparar(sesion, """
                INSERT INTO solicitud (hospital_id, componente, grupo_abo, factor_rh, prioridad, fecha_solicitud, cantidad)
                SELECT id, 'PLASMA', 'O', 'NEGATIVO', 'NORMAL', current_date, 1
                FROM hospital ORDER BY id LIMIT 1 RETURNING id
                """); var resultado = consulta.executeQuery()) {
            assertTrue(resultado.next(), "Se requieren los datos de S001");
            return resultado.getLong(1);
        }
    }

    // Simula a F2 con SQL autorizado en una sesión separada.
    private static void asignar(Connection sesion, long unidad, long solicitud) throws SQLException {
        assertEquals(1, ejecutar(sesion, """
                UPDATE unidad_sanguinea SET destino = 'ASIGNADA', solicitud_id = ?, fecha_asignacion = now()
                WHERE id = ?
                """, solicitud, unidad));
    }

    private static void fijarBloqueo(Connection sesion, long id) throws SQLException {
        sesion.setAutoCommit(false);
        try (PreparedStatement consulta = preparar(sesion,
                "SELECT id FROM unidad_sanguinea WHERE id = ? FOR UPDATE", id);
             var resultado = consulta.executeQuery()) {
            assertTrue(resultado.next());
        }
    }

    // Observa el bloqueo real para distinguir una carrera de dos operaciones que corrieron en serie.
    private static void esperarEnPostgres(Connection observador, String operacion, int cantidad) throws Exception {
        long plazo = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        try (PreparedStatement consulta = preparar(observador, """
                SELECT count(*) FROM pg_stat_activity
                WHERE datname = current_database() AND usename = current_user
                    AND pid <> pg_backend_pid() AND ltrim(query) ILIKE ?
                    AND query ILIKE '%unidad_sanguinea%' AND cardinality(pg_blocking_pids(pid)) > 0
                """, operacion + "%")) {
            while (System.nanoTime() < plazo) {
                try (var resultado = consulta.executeQuery()) {
                    resultado.next();
                    if (resultado.getInt(1) >= cantidad) {
                        return;
                    }
                }
                Thread.sleep(20);
            }
        }
        fail("PostgreSQL no mostró " + cantidad + " consulta(s) " + operacion + " esperando en la fila.");
    }

    private static String origen(Connection sesion, long id) throws SQLException {
        return texto(sesion, """
                SELECT row(u.donacion_id, u.componente, u.grupo_abo, u.factor_rh, u.fecha_vencimiento, d.*)::text
                FROM unidad_sanguinea u JOIN donacion d ON d.id = u.donacion_id WHERE u.id = ?
                """, id);
    }

    private static String saldos(Connection sesion) throws SQLException {
        return texto(sesion, "SELECT jsonb_agg(to_jsonb(s) ORDER BY s.solicitud_id)::text FROM v_solicitud_saldo s");
    }

    private static Estado estado(Connection sesion, long id) throws SQLException {
        try (PreparedStatement consulta = preparar(sesion, """
                SELECT destino, motivo_descarte, fecha_descarte, solicitud_id, fecha_asignacion
                FROM unidad_sanguinea WHERE id = ?
                """, id); var resultado = consulta.executeQuery()) {
            assertTrue(resultado.next());
            return new Estado(resultado.getString(1), resultado.getString(2),
                    resultado.getObject(3, OffsetDateTime.class), resultado.getObject(4, Long.class),
                    resultado.getObject(5, OffsetDateTime.class));
        }
    }

    private static String texto(Connection sesion, String sql, Object... parametros) throws SQLException {
        try (PreparedStatement consulta = preparar(sesion, sql, parametros); var resultado = consulta.executeQuery()) {
            assertTrue(resultado.next());
            return resultado.getString(1);
        }
    }

    private static int ejecutar(Connection sesion, String sql, Object... parametros) throws SQLException {
        try (PreparedStatement consulta = preparar(sesion, sql, parametros)) {
            return consulta.executeUpdate();
        }
    }

    private static PreparedStatement preparar(Connection sesion, String sql, Object... parametros) throws SQLException {
        PreparedStatement consulta = sesion.prepareStatement(sql);
        for (int indice = 0; indice < parametros.length; indice++) {
            consulta.setObject(indice + 1, parametros[indice]);
        }
        return consulta;
    }

    private record Estado(String destino, String motivo, OffsetDateTime fechaDescarte,
                          Long solicitudId, OffsetDateTime fechaAsignacion) {
    }
}
