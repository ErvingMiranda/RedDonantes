package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.PrioridadSolicitud;
import ni.edu.uam.reddonantes.model.Sexo;
import ni.edu.uam.reddonantes.service.SolicitudService.NuevaSolicitud;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

// Datos ficticios para las pruebas de F2 en la base local desechable, escritos con la cuenta de aplicación
// (así también se ejercitan sus permisos). Cada llamada crea filas nuevas para poder repetir la suite.
final class DatosPruebaSolicitudes {

    static final String BD_URL = System.getenv("BD_URL");

    private static Long donanteTecnico;

    private DatosPruebaSolicitudes() {
    }

    static boolean baseDesechable() {
        return BaseDesechable.permiteEscrituras(BD_URL, System.getenv("BD_PRUEBA_URL"));
    }

    static Connection abrir() throws SQLException {
        return DriverManager.getConnection(BD_URL, System.getenv("BD_USER"), System.getenv("BD_PASSWORD"));
    }

    static LocalDate hoy() {
        return LocalDate.now(SolicitudService.ZONA);
    }

    static Hospital hospitalActivo() throws SQLException {
        try (Connection sesion = abrir(); ResultSet fila = consultar(sesion,
                "SELECT id, departamento_id FROM hospital WHERE activo ORDER BY id LIMIT 1")) {
            assertTrue(fila.next(), "Se requieren los hospitales de S001");
            return new Hospital(fila.getLong(1), fila.getInt(2));
        }
    }

    static long registrar(SolicitudService servicio, Componente componente, GrupoAbo abo, FactorRh rh, int cantidad,
                          PrioridadSolicitud prioridad) throws SQLException {
        return servicio.registrar(new NuevaSolicitud(hospitalActivo().id(), componente, abo, rh, cantidad, prioridad,
                hoy(), "Prueba local F2"));
    }

    // Unidad DISPONIBLE de una donación nueva del donante técnico (inactivo: nunca aparece como candidato).
    static long crearUnidad(Componente componente, GrupoAbo abo, FactorRh rh, LocalDate vencimiento) throws SQLException {
        long donante = donanteTecnico();
        try (Connection sesion = abrir(); ResultSet fila = consultar(sesion, """
                WITH nueva AS (
                    INSERT INTO donacion (donante_id, fecha_donacion, observaciones)
                    SELECT ?, current_date - dias, 'Prueba local F2'
                    FROM generate_series(1, 20000) dias
                    WHERE NOT EXISTS (SELECT 1 FROM donacion n WHERE n.donante_id = ? AND n.fecha_donacion = current_date - dias)
                    ORDER BY dias LIMIT 1
                    RETURNING id
                )
                INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento)
                SELECT id, ?, ?, ?, ? FROM nueva RETURNING id
                """, donante, donante, componente.name(), abo.name(), rh.name(), vencimiento)) {
            assertTrue(fila.next(), "No se pudo crear la unidad de prueba");
            return fila.getLong(1);
        }
    }

    static long crearDonante(String apellidos, GrupoAbo abo, FactorRh rh, int departamentoId, Sexo sexo,
                             LocalDate nacimiento, LocalDate impedimentoHasta, boolean activo) throws SQLException {
        for (int intento = 0; intento < 5; intento++) {
            try (Connection sesion = abrir(); ResultSet fila = consultar(sesion, """
                    INSERT INTO donante (cedula, nombres, apellidos, fecha_nacimiento, sexo, grupo_abo, factor_rh,
                                         departamento_id, impedimento_hasta, impedimento_motivo, activo, fecha_baja, motivo_baja)
                    VALUES (?, 'Candidato', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                    """, cedulaFicticia(), apellidos, nacimiento, sexo.name(), abo.name(), rh.name(), departamentoId,
                    impedimentoHasta, impedimentoHasta == null ? null : "Impedimento de prueba", activo,
                    activo ? null : hoy(), activo ? null : "Baja de prueba F2")) {
                fila.next();
                return fila.getLong(1);
            } catch (SQLException e) {
                if (!"23505".equals(e.getSQLState())) {
                    throw e;
                }
            }
        }
        throw new IllegalStateException("No se encontró una cédula ficticia libre");
    }

    // Toda donación necesita al menos una unidad al confirmar (tg_donacion_exigir_unidades).
    static void crearDonacion(long donanteId, LocalDate fecha) throws SQLException {
        try (Connection sesion = abrir(); ResultSet fila = consultar(sesion, """
                WITH nueva AS (
                    INSERT INTO donacion (donante_id, fecha_donacion, observaciones)
                    VALUES (?, ?, 'Prueba local F2') RETURNING id, donante_id
                )
                INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento)
                SELECT n.id, 'PLASMA', d.grupo_abo, d.factor_rh, ?::date + 365
                FROM nueva n JOIN donante d ON d.id = n.donante_id RETURNING id
                """, donanteId, fecha, fecha)) {
            assertTrue(fila.next());
        }
    }

    static Estado estado(Connection sesion, long unidad) throws SQLException {
        try (ResultSet fila = consultar(sesion, """
                SELECT destino, solicitud_id, fecha_asignacion, fecha_descarte, motivo_descarte
                FROM unidad_sanguinea WHERE id = ?
                """, unidad)) {
            assertTrue(fila.next());
            return new Estado(fila.getString(1), fila.getObject(2, Long.class), fila.getObject(3, OffsetDateTime.class),
                    fila.getObject(4, OffsetDateTime.class), fila.getString(5));
        }
    }

    static Saldo saldo(Connection sesion, long solicitud) throws SQLException {
        try (ResultSet fila = consultar(sesion,
                "SELECT asignadas, saldo, estado FROM v_solicitud_saldo WHERE solicitud_id = ?", solicitud)) {
            assertTrue(fila.next());
            return new Saldo(fila.getInt(1), fila.getInt(2), fila.getString(3));
        }
    }

    // Toma el bloqueo de una fila en una transacción abierta, como haría otro operador a mitad de su operación.
    static void bloquear(Connection sesion, String tabla, long id) throws SQLException {
        sesion.setAutoCommit(false);
        try (ResultSet fila = consultar(sesion, "SELECT id FROM " + tabla + " WHERE id = ? FOR UPDATE", id)) {
            assertTrue(fila.next());
        }
    }

    /**
     * Espera a que PostgreSQL muestre {@code cantidad} sesiones de la cuenta bloqueadas en una lectura con
     * bloqueo de la tabla. Así se distingue una carrera real de dos operaciones que corrieron una tras otra.
     */
    static void esperarBloqueadas(Connection observador, String tabla, int cantidad) throws Exception {
        long plazo = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        try (PreparedStatement consulta = observador.prepareStatement("""
                SELECT count(*) FROM pg_stat_activity
                WHERE datname = current_database() AND usename = current_user AND pid <> pg_backend_pid()
                    AND query ~* ('from\\s+banco_sangre\\.' || ? || '\\s') AND cardinality(pg_blocking_pids(pid)) > 0
                """)) {
            consulta.setString(1, tabla);
            while (System.nanoTime() < plazo) {
                try (ResultSet fila = consulta.executeQuery()) {
                    fila.next();
                    if (fila.getInt(1) >= cantidad) {
                        return;
                    }
                }
                Thread.sleep(20);
            }
        }
        fail("PostgreSQL no mostró " + cantidad + " sesión(es) esperando el bloqueo de " + tabla + ".");
    }

    static int ejecutar(Connection sesion, String sql, Object... parametros) throws SQLException {
        try (PreparedStatement consulta = preparar(sesion, sql, parametros)) {
            return consulta.executeUpdate();
        }
    }

    private static synchronized long donanteTecnico() throws SQLException {
        if (donanteTecnico == null) {
            donanteTecnico = crearDonante("Técnico F2", GrupoAbo.O, FactorRh.NEGATIVO, 1, Sexo.M,
                    hoy().minusYears(30), null, false);
        }
        return donanteTecnico;
    }

    private static String cedulaFicticia() {
        ThreadLocalRandom azar = ThreadLocalRandom.current();
        return "%03d-%06d-%04d%c".formatted(900 + azar.nextInt(100), azar.nextInt(1_000_000), azar.nextInt(10_000),
                (char) ('A' + azar.nextInt(26)));
    }

    // El ResultSet cierra su sentencia al cerrarse (closeOnCompletion).
    private static ResultSet consultar(Connection sesion, String sql, Object... parametros) throws SQLException {
        PreparedStatement consulta = preparar(sesion, sql, parametros);
        consulta.closeOnCompletion();
        return consulta.executeQuery();
    }

    private static PreparedStatement preparar(Connection sesion, String sql, Object... parametros) throws SQLException {
        PreparedStatement consulta = sesion.prepareStatement(sql);
        for (int indice = 0; indice < parametros.length; indice++) {
            consulta.setObject(indice + 1, parametros[indice]);
        }
        return consulta;
    }

    static void comprobarSinCambios(Connection sesion, long unidad, long solicitud, Saldo saldoAntes) throws SQLException {
        assertEquals("DISPONIBLE", estado(sesion, unidad).destino());
        assertEquals(saldoAntes, saldo(sesion, solicitud));
    }

    record Hospital(long id, int departamentoId) {
    }

    record Estado(String destino, Long solicitudId, OffsetDateTime fechaAsignacion, OffsetDateTime fechaDescarte,
                  String motivo) {
    }

    record Saldo(int asignadas, int saldo, String estado) {
    }
}
