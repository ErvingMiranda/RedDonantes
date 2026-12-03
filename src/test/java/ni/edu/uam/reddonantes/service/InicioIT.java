package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.InicioDAO.DatosInicio;
import ni.edu.uam.reddonantes.dao.InicioDAO.SolicitudUrgente;
import ni.edu.uam.reddonantes.dao.InicioDAO.UnidadPorVencer;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.PrioridadSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.NuevaSolicitud;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@EnabledIfEnvironmentVariable(named = "BD_INICIO_PRUEBA", matches = "1")
class InicioIT {

    private final InicioService inicio = new InicioService();
    private final SolicitudService solicitudes = new SolicitudService();
    private final LocalDate hoy = solicitudes.hoy();

    @Test
    void comparaInicioConSqlEInventarioDesdeUnaBaseVaciaHastaLaAsignacion() throws SQLException {
        String url = System.getenv("BD_URL");
        assumeTrue(BaseDesechable.permiteEscrituras(url, System.getenv("BD_PRUEBA_URL")),
                "Inicio requiere una base local desechable, con V001–V005 y sin semilla.");
        try (Connection bd = DriverManager.getConnection(url, System.getenv("BD_USER"), System.getenv("BD_PASSWORD"))) {
            assertEquals(0L, escalar(bd, "SELECT count(*) FROM donante"), "Esta prueba requiere una base vacía.");
            assertEquals(new DatosInicio(0, List.of(), 0, 0, List.of(), List.of()), inicio.consultar(hoy));

            long donante = donante(bd, "999-010190-0001A");
            long otroDonante = donante(bd, "999-010190-0002B");
            long inactivo = donante(bd, "999-010190-0003C");
            ejecutar(bd, "UPDATE donante SET activo = false, fecha_baja = ?, motivo_baja = 'Prueba' WHERE id = ?",
                    hoy, inactivo);
            long hospital = escalar(bd, "INSERT INTO hospital(nombre, departamento_id) VALUES ('Hospital Inicio', 1) RETURNING id");
            long urgente = solicitud(hospital, PrioridadSolicitud.URGENTE, 2);
            long normal = solicitud(hospital, PrioridadSolicitud.NORMAL, 1);
            long completa = solicitud(hospital, PrioridadSolicitud.URGENTE, 1);

            unidad(bd, donante, hoy.minusDays(1));
            long venceHoy = unidad(bd, donante, hoy);
            long venceEnSiete = unidad(bd, donante, hoy.plusDays(7));
            unidad(bd, donante, hoy.plusDays(8));
            long descartada = unidad(bd, donante, hoy.plusDays(3));
            long asignada = unidad(bd, donante, hoy.plusDays(3));
            new InventarioService().descartar(descartada, "Prueba");
            solicitudes.asignar(completa, List.of(asignada));
            DatosInicio inicial = comparar(bd);
            assertEquals(4, inicial.disponibles());
            assertEquals(3, inicial.elegibles());
            assertEquals(1, inicial.vencidasSinDescartar());
            assertEquals(List.of(venceHoy, venceEnSiete), inicial.unidades().stream().map(UnidadPorVencer::id).toList());
            assertEquals(List.of(urgente), inicial.urgentes().stream().map(SolicitudUrgente::id).toList());
            assertEquals(2, inicial.urgentes().getFirst().saldo());
            assertEquals(2, inicial.solicitudesConSaldo());

            solicitudes.asignar(urgente, List.of(venceHoy));
            DatosInicio parcial = comparar(bd);
            assertEquals(1, parcial.urgentes().getFirst().saldo());
            assertEquals(1, parcial.porVencer());
            solicitudes.asignar(urgente, List.of(venceEnSiete));
            assertEquals(0, comparar(bd).urgentesConSaldo());
            assertEquals(List.of(normal), solicitudes.listar().stream().filter(s -> s.saldo() > 0).map(s -> s.id()).toList());

            // Las plaquetas duran 5 días y avisan 2 días antes: hoy todavía están vigentes.
            new DonacionService().registrar(otroDonante, null, hoy, Set.of(Componente.PLAQUETAS), null);
            DatosInicio despues = comparar(bd);
            assertEquals(3, despues.disponibles());
            assertEquals(2, despues.elegibles());
            assertEquals(0, despues.porVencer());

            long plaquetasEnDos = unidad(bd, donante, Componente.PLAQUETAS, hoy.plusDays(2));
            unidad(bd, donante, Componente.PLAQUETAS, hoy.plusDays(3));
            long plasmaEnTreinta = unidad(bd, donante, Componente.PLASMA, hoy.plusDays(30));
            unidad(bd, donante, Componente.PLASMA, hoy.plusDays(31));
            DatosInicio umbrales = comparar(bd);
            assertEquals(2, umbrales.porVencer());
            assertEquals(List.of(plaquetasEnDos, plasmaEnTreinta),
                    umbrales.unidades().stream().map(UnidadPorVencer::id).toList());
        }
    }

    private DatosInicio comparar(Connection bd) throws SQLException {
        DatosInicio datos = inicio.consultar(hoy);
        assertEquals(escalar(bd, "SELECT count(*) FROM donante WHERE activo"), datos.donantesActivos());
        assertEquals(escalar(bd, "SELECT count(*) FROM unidad_sanguinea WHERE destino = 'DISPONIBLE'"), datos.disponibles());
        assertEquals(escalar(bd, """
                SELECT count(*) FROM unidad_sanguinea WHERE destino = 'DISPONIBLE' AND fecha_vencimiento >= ?
                """, hoy), datos.elegibles());
        assertEquals(escalar(bd, """
                SELECT count(*) FROM unidad_sanguinea WHERE destino = 'DISPONIBLE'
                AND fecha_vencimiento BETWEEN ? AND ? + CASE componente
                    WHEN 'PLAQUETAS' THEN 2 WHEN 'GLOBULOS_ROJOS' THEN 7 ELSE 30 END
                """, hoy, hoy), datos.porVencer());
        for (var grupo : datos.existencias()) {
            assertEquals(escalar(bd, """
                    SELECT count(*) FROM unidad_sanguinea
                    WHERE destino = 'DISPONIBLE' AND grupo_abo = ? AND factor_rh = ?
                    """, grupo.abo().name(), grupo.rh().name()), grupo.disponibles());
            assertEquals(escalar(bd, """
                    SELECT count(*) FROM unidad_sanguinea
                    WHERE destino = 'DISPONIBLE' AND grupo_abo = ? AND factor_rh = ?
                    AND componente = 'GLOBULOS_ROJOS' AND fecha_vencimiento >= ?
                    """, grupo.abo().name(), grupo.rh().name(), hoy), grupo.globulosRojosElegibles());
        }
        String conSaldo = """
                SELECT count(*) FROM solicitud s WHERE s.cantidad >
                    (SELECT count(*) FROM unidad_sanguinea u WHERE u.solicitud_id = s.id AND u.destino = 'ASIGNADA')
                """;
        assertEquals(escalar(bd, conSaldo), datos.solicitudesConSaldo());
        assertEquals(escalar(bd, conSaldo + " AND s.prioridad = 'URGENTE'"), datos.urgentesConSaldo());
        assertEquals(new InventarioService().listar().stream().filter(InventarioService.Unidad::elegible).count(),
                datos.elegibles());
        assertEquals(solicitudes.listar().stream().filter(s -> s.saldo() > 0).count(), datos.solicitudesConSaldo());
        return datos;
    }

    private long solicitud(long hospital, PrioridadSolicitud prioridad, int cantidad) {
        return solicitudes.registrar(new NuevaSolicitud(hospital, Componente.GLOBULOS_ROJOS, GrupoAbo.O,
                FactorRh.NEGATIVO, cantidad, prioridad, hoy, null));
    }

    private long donante(Connection bd, String cedula) throws SQLException {
        return escalar(bd, """
                INSERT INTO donante (cedula, nombres, apellidos, fecha_nacimiento, sexo, grupo_abo, factor_rh, departamento_id)
                VALUES (?, 'Nombre', 'Prueba', DATE '1990-01-01', 'M', 'O', 'NEGATIVO', 1) RETURNING id
                """, cedula);
    }

    private long unidad(Connection bd, long donante, LocalDate vencimiento) throws SQLException {
        return unidad(bd, donante, Componente.GLOBULOS_ROJOS, vencimiento);
    }

    private long unidad(Connection bd, long donante, Componente componente, LocalDate vencimiento) throws SQLException {
        return escalar(bd, """
                WITH donacion_nueva AS (
                    INSERT INTO donacion (donante_id, fecha_donacion) VALUES (?, ?) RETURNING id
                )
                INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento)
                SELECT id, ?, 'O', 'NEGATIVO', ? FROM donacion_nueva RETURNING id
                """, donante, hoy.minusDays(30), componente.name(), vencimiento);
    }

    private static long escalar(Connection bd, String sql, Object... valores) throws SQLException {
        try (var consulta = bd.prepareStatement(sql)) {
            for (int i = 0; i < valores.length; i++) {
                consulta.setObject(i + 1, valores[i]);
            }
            try (var filas = consulta.executeQuery()) {
                filas.next();
                return filas.getLong(1);
            }
        }
    }

    private static void ejecutar(Connection bd, String sql, Object... valores) throws SQLException {
        try (var sentencia = bd.prepareStatement(sql)) {
            for (int i = 0; i < valores.length; i++) {
                sentencia.setObject(i + 1, valores[i]);
            }
            sentencia.executeUpdate();
        }
    }
}
