package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DonacionDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.JPAUtil;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO;
import ni.edu.uam.reddonantes.informes.FilaUnidadInforme;
import ni.edu.uam.reddonantes.informes.TextoInforme;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.InformeService.FiltroInventario;
import ni.edu.uam.reddonantes.service.InformeService.InformePreparado;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Array;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// T08 contra la base local desechable: los tres PDF salen de datos reales y coinciden con la selección, los filtros,
// la fecha de corte y los totales que da SQL directo sobre las mismas filas. Los PDF quedan en target/informes-t08.
class InformesT08IT {

    private static final String BD_URL = System.getenv("BD_URL");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String MARIA = "281-010195-0003C";   // A+ · León (S001)
    private static final String PEDRO = "441-050580-0006F";   // B− · Matagalpa (S001)
    private static final String DE_BAJA = "161-090970-0010K"; // dado de baja en S001
    private static final Path SALIDA = Path.of("target", "informes-t08");

    private final MotorQueAnota motor = new MotorQueAnota();
    private final InformeService informes = new InformeService(new DonanteDAO(), new DonacionDAO(),
            new UnidadSanguineaDAO(), motor, Clock.systemDefaultZone());

    @BeforeAll
    static void verificarBaseDesechable() throws Exception {
        assumeTrue(BaseDesechable.permiteEscrituras(BD_URL, System.getenv("BD_PRUEBA_URL")),
                "T08 requiere BD_URL y BD_PRUEBA_URL hacia la misma base local desechable.");
        Files.createDirectories(SALIDA);
    }

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    @Test
    void t08CarnetCoincideConElDonanteSeleccionadoYRechazaLosQueNoCorresponden() throws Exception {
        long maria = idDonante(MARIA);
        long pedro = idDonante(PEDRO);

        guardar(informes.prepararCarnet(maria));
        assertEquals(maria, motor.parametros.get("P_ID_DONANTE"));
        assertTrue(motor.texto.contains("María José Prueba Tres"));
        assertTrue(motor.texto.contains(MARIA));
        assertTrue(motor.texto.contains("A+"));
        assertTrue(motor.texto.contains("León"));
        assertFalse(motor.texto.contains("Pedro"));

        informes.prepararCarnet(pedro);
        assertTrue(motor.texto.contains("Pedro Prueba Seis"));
        assertTrue(motor.texto.contains("B−"));
        assertTrue(motor.texto.contains("Matagalpa"));
        assertFalse(motor.texto.contains("María José"));

        assertThrows(ValidacionException.class, () -> informes.prepararCarnet(idDonante(DE_BAJA)));
        assertThrows(ValidacionException.class, () -> informes.prepararCarnet(maximo("donante") + 1000));
    }

    @Test
    void t08ConstanciaCoincideConElHistorialYDistingueDosDonaciones() throws Exception {
        long donante = idDonante(MARIA);
        DonacionCreada primera = crearDonacion(MARIA, List.of("PLASMA"), LocalDate.of(2000, 1, 1));
        DonacionCreada segunda = crearDonacion(MARIA, List.of("PLAQUETAS", "GLOBULOS_ROJOS"), LocalDate.of(2000, 1, 1));
        Donacion enHistorial = new DonacionDAO().listarPorDonante(donante).stream()
                .filter(donacion -> donacion.getId() == segunda.id()).findFirst().orElseThrow();
        assertEquals(segunda.fecha(), enHistorial.getFechaDonacion());

        InformePreparado constancia = informes.prepararConstancia(segunda.id());
        guardar(constancia);
        assertEquals(segunda.id(), motor.parametros.get("P_ID_DONACION"));
        assertTrue(motor.texto.contains("realizó una donación de sangre el " + segunda.fecha().format(FECHA)
                + ", registrada en Flevia con el número " + segunda.id() + "."));
        assertTrue(motor.texto.contains("2 · Glóbulos rojos (" + codigo(idUnidad(segunda.id(), "GLOBULOS_ROJOS"))
                + "), Plaquetas (" + codigo(idUnidad(segunda.id(), "PLAQUETAS")) + ")"));
        assertTrue(motor.texto.contains("Fecha de emisión\n" + LocalDate.now().format(FECHA)));
        assertFalse(motor.texto.contains(primera.fecha().format(FECHA)));

        informes.prepararConstancia(primera.id());
        assertTrue(motor.texto.contains("realizó una donación de sangre el " + primera.fecha().format(FECHA)));
        assertTrue(motor.texto.contains("1 · Plasma (" + codigo(primera.unidades().get(0)) + ")"));
        assertFalse(motor.texto.contains(segunda.fecha().format(FECHA)));

        long inexistente = maximo("donacion") + 1000;
        assertEquals("No existe la donación N.º " + inexistente + ".", assertThrows(ValidacionException.class,
                () -> informes.prepararConstancia(inexistente)).getMessage());
        assertThrows(ValidacionException.class,
                () -> informes.prepararConstancia(InformeService.leerNumeroDonacion("12a")));
    }

    @Test
    void t08InventarioCoincideConSqlPorRangoComponenteGrupoYEstadoVacio() throws Exception {
        // Una semana propia lejos de hoy: ninguna otra prueba crea unidades ahí.
        LocalDate base = LocalDate.of(2090, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(0, 20_000) * 8L);
        long grA = crearUnidad(MARIA, "GLOBULOS_ROJOS", base);
        long plasmaA = crearUnidad(MARIA, "PLASMA", base.plusDays(1));
        long plaqB = crearUnidad(PEDRO, "PLAQUETAS", base.plusDays(2));
        long grB = crearUnidad(PEDRO, "GLOBULOS_ROJOS", base.plusDays(3));
        long fueraDeRango = crearUnidad(PEDRO, "PLASMA", base.plusDays(8));
        long asignada = crearUnidad(PEDRO, "PLASMA", base.plusDays(4));
        asignar(asignada, "PLASMA", "B", "NEGATIVO");
        long descartada = crearUnidad(MARIA, "PLASMA", base.plusDays(5));
        new InventarioService().descartar(descartada, "Prueba T08");

        FiltroInventario semana = new FiltroInventario(base, base.plusDays(7), null, null, null);
        guardar(informes.prepararInventario(semana));
        assertEquals(List.of(grA, grB, plasmaA, plaqB), ids());
        assertEquals(idsSql(base, base.plusDays(7), null, null, null), ids());
        assertTrue(motor.texto.contains("Subtotal Glóbulos rojos: 2 unidades"));
        assertTrue(motor.texto.contains("Subtotal Plasma: 1 unidad"));
        assertTrue(motor.texto.contains("Total: 4 unidades disponibles"));
        assertTrue(motor.texto.contains("Vencimiento del " + base.format(FECHA) + " al " + base.plusDays(7).format(FECHA)));
        assertFalse(ids().contains(fueraDeRango));

        informes.prepararInventario(new FiltroInventario(base, base.plusDays(8), Componente.PLASMA, null, null));
        assertEquals(List.of(plasmaA, fueraDeRango), ids());
        assertEquals(idsSql(base, base.plusDays(8), "PLASMA", null, null), ids());
        assertTrue(motor.texto.contains("Componente: Plasma"));

        informes.prepararInventario(new FiltroInventario(base, base.plusDays(7), null, GrupoAbo.B, FactorRh.NEGATIVO));
        assertEquals(List.of(grB, plaqB), ids());
        assertEquals(idsSql(base, base.plusDays(7), null, "B", "NEGATIVO"), ids());
        assertTrue(motor.texto.contains("Grupo: B−"));

        InformePreparado vacio = informes.prepararInventario(
                new FiltroInventario(LocalDate.of(1901, 1, 1), LocalDate.of(1901, 1, 7), null, null, null));
        guardar(vacio, "inventario-vacio.pdf");
        assertEquals(0, vacio.registros());
        assertTrue(motor.texto.contains("No hay unidades disponibles que venzan en el rango y con los filtros elegidos."));

        motor.texto = null;
        assertThrows(ValidacionException.class, () -> informes.prepararInventario(
                new FiltroInventario(base.plusDays(7), base, null, null, null)));
        assertNull(motor.texto, "Con fechas invertidas no se genera ningún PDF");
    }

    @Test
    void t08VencidasYVenceHoySeClasificanComoEnInventarioYLosTotalesCuadranConSql() throws Exception {
        LocalDate hoy = LocalDate.now();
        long vencida = crearUnidad(PEDRO, "GLOBULOS_ROJOS", hoy.minusDays(1));
        long venceHoy = crearUnidad(PEDRO, "GLOBULOS_ROJOS", hoy);
        long enSiete = crearUnidad(PEDRO, "GLOBULOS_ROJOS", hoy.plusDays(7));
        long enOcho = crearUnidad(PEDRO, "GLOBULOS_ROJOS", hoy.plusDays(8));
        LocalDate desde = hoy.minusDays(1);
        LocalDate hasta = hoy.plusDays(8);

        guardar(informes.prepararInventario(new FiltroInventario(desde, hasta, Componente.GLOBULOS_ROJOS,
                GrupoAbo.B, FactorRh.NEGATIVO)), "inventario-vencidas-y-hoy.pdf");
        assertEquals(hoy, motor.parametros.get("P_FECHA_CORTE"));
        assertEquals(new Fila(-1, "Vencida", false), fila(vencida));
        assertEquals(new Fila(0, "Por vencer", true), fila(venceHoy));
        assertEquals(new Fila(7, "Por vencer", true), fila(enSiete));
        assertEquals(new Fila(8, "Vigente", true), fila(enOcho));

        List<Long> esperadas = idsSql(desde, hasta, "GLOBULOS_ROJOS", "B", "NEGATIVO");
        assertEquals(esperadas, ids());
        long elegibles = contarSql(desde, hasta, "fecha_vencimiento >= ?", hoy);
        // Todas las unidades del caso son glóbulos rojos: su aviso es de 7 días.
        long porVencer = contarSql(desde, hasta, "fecha_vencimiento BETWEEN ?::date AND ?::date + 7", hoy, hoy);
        long vencidas = contarSql(desde, hasta, "fecha_vencimiento < ?", hoy);
        assertTrue(motor.texto.contains("Total: " + esperadas.size() + " unidades disponibles"));
        assertTrue(motor.texto.contains(elegibles + " elegibles · " + porVencer + " por vencer · " + vencidas
                + (vencidas == 1 ? " vencida" : " vencidas") + " sin descartar"));

        // Misma regla que la pantalla de Inventario: disponibles por destino y elegibles con la misma fecha.
        List<Unidad> pantalla = new InventarioService().listar().stream()
                .filter(unidad -> esperadas.contains(unidad.datos().id())).toList();
        assertEquals(esperadas.size(), pantalla.size());
        assertEquals(elegibles, pantalla.stream().filter(Unidad::elegible).count());
    }

    private List<Long> ids() {
        return motor.filasInventario().stream().map(FilaUnidadInforme::getIdUnidad).toList();
    }

    private Fila fila(long id) {
        FilaUnidadInforme fila = motor.filasInventario().stream()
                .filter(candidata -> candidata.getIdUnidad() == id).findFirst().orElseThrow();
        return new Fila(fila.getDiasRestantes(), fila.getCaducidad(), fila.getElegible());
    }

    private record Fila(int dias, String caducidad, boolean elegible) {
    }

    private record DonacionCreada(long id, LocalDate fecha, List<Long> unidades) {
    }

    private void guardar(InformePreparado informe) {
        guardar(informe, informe.nombreSugerido());
    }

    private void guardar(InformePreparado informe, String nombre) {
        assertTrue(TextoInforme.esPdfConDejaVu(informe.pdf()));
        informes.guardar(informe, SALIDA.resolve(nombre));
    }

    private static String codigo(long id) {
        return InformeService.codigoUnidad(id);
    }

    // Mismo orden que el informe: componente (orden del enum), vencimiento e ID.
    private static List<Long> idsSql(LocalDate desde, LocalDate hasta, String componente, String grupo, String factor)
            throws SQLException {
        try (Connection sesion = abrir(); PreparedStatement consulta = sesion.prepareStatement("""
                SELECT id FROM unidad_sanguinea
                WHERE destino = 'DISPONIBLE' AND fecha_vencimiento BETWEEN ? AND ?
                    AND (?::text IS NULL OR componente = ?::text)
                    AND (?::text IS NULL OR (grupo_abo = ?::text AND factor_rh = ?::text))
                ORDER BY CASE componente WHEN 'GLOBULOS_ROJOS' THEN 1 WHEN 'PLASMA' THEN 2 ELSE 3 END,
                    fecha_vencimiento, id
                """)) {
            consulta.setObject(1, desde);
            consulta.setObject(2, hasta);
            consulta.setString(3, componente);
            consulta.setString(4, componente);
            consulta.setString(5, grupo);
            consulta.setString(6, grupo);
            consulta.setString(7, factor);
            List<Long> ids = new ArrayList<>();
            try (ResultSet filas = consulta.executeQuery()) {
                while (filas.next()) {
                    ids.add(filas.getLong(1));
                }
            }
            return ids;
        }
    }

    private static long contarSql(LocalDate desde, LocalDate hasta, String condicion, Object... valores)
            throws SQLException {
        try (Connection sesion = abrir(); PreparedStatement consulta = sesion.prepareStatement("""
                SELECT count(*) FROM unidad_sanguinea
                WHERE destino = 'DISPONIBLE' AND fecha_vencimiento BETWEEN ? AND ?
                    AND componente = 'GLOBULOS_ROJOS' AND grupo_abo = 'B' AND factor_rh = 'NEGATIVO' AND
                """ + condicion)) {
            consulta.setObject(1, desde);
            consulta.setObject(2, hasta);
            for (int indice = 0; indice < valores.length; indice++) {
                consulta.setObject(indice + 3, valores[indice]);
            }
            try (ResultSet filas = consulta.executeQuery()) {
                filas.next();
                return filas.getLong(1);
            }
        }
    }

    private static Connection abrir() throws SQLException {
        return DriverManager.getConnection(BD_URL, System.getenv("BD_USER"), System.getenv("BD_PASSWORD"));
    }

    private static long idDonante(String cedula) throws SQLException {
        try (Connection sesion = abrir();
             PreparedStatement consulta = sesion.prepareStatement("SELECT id FROM donante WHERE cedula = ?")) {
            consulta.setString(1, cedula);
            try (ResultSet fila = consulta.executeQuery()) {
                assertTrue(fila.next(), "Se requieren los datos de S001");
                return fila.getLong(1);
            }
        }
    }

    private static long maximo(String tabla) throws SQLException {
        try (Connection sesion = abrir(); PreparedStatement consulta = sesion.prepareStatement(
                "SELECT coalesce(max(id), 0) FROM " + tabla); ResultSet fila = consulta.executeQuery()) {
            fila.next();
            return fila.getLong(1);
        }
    }

    private static long crearUnidad(String cedula, String componente, LocalDate vencimiento) throws SQLException {
        return crearDonacion(cedula, List.of(componente), vencimiento).unidades().get(0);
    }

    // Donación con sus unidades en un día libre del donante, para poder repetir la suite en la misma base.
    private static DonacionCreada crearDonacion(String cedula, List<String> componentes, LocalDate vencimiento)
            throws SQLException {
        try (Connection sesion = abrir(); PreparedStatement consulta = sesion.prepareStatement("""
                WITH donante_prueba AS (
                    SELECT id, grupo_abo, factor_rh FROM donante WHERE cedula = ?
                ), nueva AS (
                    INSERT INTO donacion (donante_id, fecha_donacion, observaciones)
                    SELECT d.id, current_date - dias, 'Prueba local T08'
                    FROM donante_prueba d CROSS JOIN generate_series(1, 3650) dias
                    WHERE NOT EXISTS (SELECT 1 FROM donacion n
                                      WHERE n.donante_id = d.id AND n.fecha_donacion = current_date - dias)
                    ORDER BY dias LIMIT 1
                    RETURNING id, fecha_donacion
                ), unidades AS (
                    INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento)
                    SELECT nueva.id, c.componente, d.grupo_abo, d.factor_rh, ?
                    FROM nueva CROSS JOIN donante_prueba d
                    CROSS JOIN unnest(?::text[]) WITH ORDINALITY AS c (componente, orden)
                    ORDER BY c.orden
                    RETURNING id
                )
                SELECT nueva.id, nueva.fecha_donacion, (SELECT array_agg(id ORDER BY id) FROM unidades)
                FROM nueva
                """)) {
            consulta.setString(1, cedula);
            consulta.setObject(2, vencimiento);
            consulta.setArray(3, sesion.createArrayOf("text", componentes.toArray()));
            try (ResultSet fila = consulta.executeQuery()) {
                assertTrue(fila.next(), "Se requieren los datos de S001");
                Array unidades = fila.getArray(3);
                List<Long> ids = Arrays.stream((Long[]) unidades.getArray()).toList();
                return new DonacionCreada(fila.getLong(1), fila.getObject(2, LocalDate.class), ids);
            }
        }
    }

    private static long idUnidad(long donacion, String componente) throws SQLException {
        try (Connection sesion = abrir(); PreparedStatement consulta = sesion.prepareStatement(
                "SELECT id FROM unidad_sanguinea WHERE donacion_id = ? AND componente = ?")) {
            consulta.setLong(1, donacion);
            consulta.setString(2, componente);
            try (ResultSet fila = consulta.executeQuery()) {
                assertTrue(fila.next());
                return fila.getLong(1);
            }
        }
    }

    // Simula a F2 con SQL autorizado: una solicitud del mismo componente y grupo recibe la unidad.
    private static void asignar(long unidad, String componente, String grupo, String factor) throws SQLException {
        try (Connection sesion = abrir()) {
            long solicitud;
            try (PreparedStatement consulta = sesion.prepareStatement("""
                    INSERT INTO solicitud (hospital_id, componente, grupo_abo, factor_rh, prioridad, fecha_solicitud, cantidad)
                    SELECT id, ?, ?, ?, 'NORMAL', current_date, 1 FROM hospital ORDER BY id LIMIT 1
                    RETURNING id
                    """)) {
                consulta.setString(1, componente);
                consulta.setString(2, grupo);
                consulta.setString(3, factor);
                try (ResultSet fila = consulta.executeQuery()) {
                    assertTrue(fila.next(), "Se requieren los datos de S001");
                    solicitud = fila.getLong(1);
                }
            }
            try (PreparedStatement consulta = sesion.prepareStatement("""
                    UPDATE unidad_sanguinea SET destino = 'ASIGNADA', solicitud_id = ?, fecha_asignacion = now()
                    WHERE id = ?
                    """)) {
                consulta.setLong(1, solicitud);
                consulta.setLong(2, unidad);
                assertEquals(1, consulta.executeUpdate());
            }
        }
    }
}
